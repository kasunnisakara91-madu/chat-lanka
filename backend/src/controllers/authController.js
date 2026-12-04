import crypto from 'node:crypto';
import bcrypt from 'bcryptjs';
import {
  User,
  RefreshToken,
  EncryptionKey,
  Device,
  Contact,
  BlockedUser,
  GroupMember,
  Status,
  StatusView,
  Notification,
} from '../models/index.js';
import { env } from '../config/env.js';
import { deleteMediaAsset } from '../config/cloudinary.js';
import { normalizePhoneE164 } from '../utils/phone.js';
import {
  generateOpaqueRefreshToken,
  generateRecoveryCode,
  hashToken,
  signAccessToken,
} from '../utils/jwt.js';
import { fail, ok } from '../utils/response.js';

const BCRYPT_ROUNDS = 12;

async function issueSessionTokens(user, deviceId = 'default') {
  const accessToken = signAccessToken({
    sub: user._id.toString(),
    username: user.username,
  });

  const rawRefreshToken = generateOpaqueRefreshToken();
  const tokenHash = hashToken(rawRefreshToken);
  const familyId = crypto.randomUUID();
  const expiresAt = new Date(Date.now() + env.jwtRefreshExpiresInDays * 24 * 60 * 60 * 1000);

  await RefreshToken.create({
    userId: user._id,
    tokenHash,
    familyId,
    deviceId,
    expiresAt,
  });

  return { accessToken, refreshToken: rawRefreshToken };
}

export async function register(req, res) {
  const {
    countryCode,
    phoneNumber,
    username,
    displayName,
    password,
    deviceId = 'default',
    deviceName = 'Android Device',
    identityPublicKey,
  } = req.body;

  const normalized = normalizePhoneE164(phoneNumber, countryCode || 'LK');
  if (!normalized) {
    return fail(res, 'Please enter a valid international phone number for the selected country.', 400);
  }

  const normalizedUsername = username.toLowerCase().trim();
  const existing = await User.findOne({
    $or: [{ phoneNumber: normalized.e164 }, { username: normalizedUsername }],
  });

  if (existing) {
    if (existing.phoneNumber === normalized.e164) {
      return fail(res, 'An account with this phone number is already registered.', 409);
    }
    return fail(res, 'This username is already taken.', 409);
  }

  const recoveryCode = generateRecoveryCode();
  const [passwordHash, recoveryCodeHash] = await Promise.all([
    bcrypt.hash(password, BCRYPT_ROUNDS),
    bcrypt.hash(recoveryCode, BCRYPT_ROUNDS),
  ]);

  const user = await User.create({
    phoneNumber: normalized.e164,
    countryCode: normalized.countryCode,
    callingCode: normalized.callingCode,
    username: normalizedUsername,
    displayName: displayName.trim(),
    passwordHash,
    recoveryCodeHash,
    isOnline: true,
    lastSeen: new Date(),
  });

  if (identityPublicKey) {
    await EncryptionKey.findOneAndUpdate(
      { userId: user._id, deviceId },
      { identityPublicKey, keyVersion: 1 },
      { upsert: true, new: true }
    );
  }

  await Device.findOneAndUpdate(
    { userId: user._id, deviceId },
    { deviceName, platform: 'android', lastActiveAt: new Date() },
    { upsert: true }
  );

  const tokens = await issueSessionTokens(user, deviceId);

  return ok(
    res,
    {
      user: user.toPublicProfile({ includePhone: true }),
      ...tokens,
      recoveryCode,
      recoveryNotice:
        'Save this verified recovery code securely. Because CHAT LANKA does not verify phone ownership via SMS OTP, this recovery code is required to reset a forgotten password.',
    },
    'Registration successful.',
    201
  );
}

export async function login(req, res) {
  const { phoneNumber, countryCode = 'LK', password, deviceId = 'default', deviceName = 'Android Device' } = req.body;
  const normalized = normalizePhoneE164(phoneNumber, countryCode);
  if (!normalized) {
    return fail(res, 'Invalid phone number format.', 400);
  }

  const user = await User.findOne({ phoneNumber: normalized.e164 }).select('+passwordHash');
  if (!user) {
    return fail(res, 'Invalid phone number or password.', 401);
  }

  const matches = await bcrypt.compare(password, user.passwordHash);
  if (!matches) {
    return fail(res, 'Invalid phone number or password.', 401);
  }

  user.isOnline = true;
  user.lastSeen = new Date();
  await user.save();

  await Device.findOneAndUpdate(
    { userId: user._id, deviceId },
    { deviceName, platform: 'android', lastActiveAt: new Date() },
    { upsert: true }
  );

  const tokens = await issueSessionTokens(user, deviceId);
  return ok(
    res,
    {
      user: user.toPublicProfile({ includePhone: true }),
      ...tokens,
    },
    'Login successful.'
  );
}

export async function refresh(req, res) {
  const { refreshToken, deviceId = 'default' } = req.body;
  const tokenHash = hashToken(refreshToken);

  const stored = await RefreshToken.findOne({ tokenHash });
  if (!stored) {
    return fail(res, 'Invalid refresh token.', 401);
  }

  // Reuse detection: if an already-revoked refresh token is presented, revoke the entire family.
  if (stored.revokedAt) {
    await RefreshToken.updateMany(
      { familyId: stored.familyId, revokedAt: null },
      { $set: { revokedAt: new Date() } }
    );
    return fail(res, 'Session compromised or expired. Please sign in again.', 401);
  }

  if (stored.expiresAt <= new Date()) {
    return fail(res, 'Refresh token expired. Please sign in again.', 401);
  }

  const user = await User.findById(stored.userId);
  if (!user) {
    return fail(res, 'Account no longer exists.', 401);
  }

  const newRawRefresh = generateOpaqueRefreshToken();
  const newTokenHash = hashToken(newRawRefresh);
  const newExpiresAt = new Date(Date.now() + env.jwtRefreshExpiresInDays * 24 * 60 * 60 * 1000);

  stored.revokedAt = new Date();
  stored.replacedByTokenHash = newTokenHash;
  await stored.save();

  await RefreshToken.create({
    userId: user._id,
    tokenHash: newTokenHash,
    familyId: stored.familyId,
    deviceId: stored.deviceId || deviceId,
    expiresAt: newExpiresAt,
  });

  const accessToken = signAccessToken({
    sub: user._id.toString(),
    username: user.username,
  });

  return ok(res, { accessToken, refreshToken: newRawRefresh }, 'Token refreshed.');
}

export async function logout(req, res) {
  const { refreshToken } = req.body || {};
  if (refreshToken) {
    const tokenHash = hashToken(refreshToken);
    await RefreshToken.updateOne(
      { tokenHash, userId: req.user._id },
      { $set: { revokedAt: new Date() } }
    );
  } else {
    await RefreshToken.updateMany(
      { userId: req.user._id, revokedAt: null },
      { $set: { revokedAt: new Date() } }
    );
  }

  await User.updateOne(
    { _id: req.user._id },
    { $set: { isOnline: false, lastSeen: new Date() } }
  );

  return ok(res, null, 'Logged out successfully.');
}

export async function forgotPassword(req, res) {
  const { phoneNumber, countryCode = 'LK', recoveryCode, newPassword } = req.body;
  const normalized = normalizePhoneE164(phoneNumber, countryCode);
  if (!normalized) {
    return fail(res, 'Invalid phone number format.', 400);
  }

  const user = await User.findOne({ phoneNumber: normalized.e164 }).select('+recoveryCodeHash');
  if (!user) {
    return fail(res, 'Invalid phone number or recovery code.', 401);
  }

  const validRecovery = await bcrypt.compare(recoveryCode.trim().toUpperCase(), user.recoveryCodeHash);
  if (!validRecovery) {
    return fail(res, 'Invalid phone number or recovery code.', 401);
  }

  const nextRecoveryCode = generateRecoveryCode();
  user.passwordHash = await bcrypt.hash(newPassword, BCRYPT_ROUNDS);
  user.recoveryCodeHash = await bcrypt.hash(nextRecoveryCode, BCRYPT_ROUNDS);
  await user.save();

  // Revoke all active refresh tokens upon password reset
  await RefreshToken.updateMany(
    { userId: user._id, revokedAt: null },
    { $set: { revokedAt: new Date() } }
  );

  return ok(
    res,
    { newRecoveryCode: nextRecoveryCode },
    'Password reset successful. Save your newly rotated recovery code.'
  );
}

export async function rotateRecoveryCode(req, res) {
  const { currentPassword } = req.body;
  const user = await User.findById(req.user._id).select('+passwordHash');
  if (!user) return fail(res, 'Account not found.', 404);

  const valid = await bcrypt.compare(currentPassword, user.passwordHash);
  if (!valid) return fail(res, 'Current password is incorrect.', 401);

  const recoveryCode = generateRecoveryCode();
  user.recoveryCodeHash = await bcrypt.hash(recoveryCode, BCRYPT_ROUNDS);
  await user.save();

  return ok(res, { recoveryCode }, 'Recovery code rotated successfully.');
}

export async function deleteAccount(req, res) {
  const { password } = req.body;
  const user = await User.findById(req.user._id).select('+passwordHash');
  if (!user) return fail(res, 'Account not found.', 404);

  const valid = await bcrypt.compare(password, user.passwordHash);
  if (!valid) {
    return fail(res, 'Password verification failed.', 401);
  }

  if (user.profilePicture?.publicId) {
    await deleteMediaAsset(user.profilePicture.publicId, 'image').catch(() => {});
  }

  const statuses = await Status.find({ userId: user._id });
  for (const s of statuses) {
    if (s.mediaPublicId) {
      await deleteMediaAsset(s.mediaPublicId, s.type === 'video' ? 'video' : 'image').catch(() => {});
    }
  }

  await Promise.all([
    RefreshToken.deleteMany({ userId: user._id }),
    EncryptionKey.deleteMany({ userId: user._id }),
    Device.deleteMany({ userId: user._id }),
    Contact.deleteMany({ $or: [{ ownerId: user._id }, { contactUserId: user._id }] }),
    BlockedUser.deleteMany({ $or: [{ blockerId: user._id }, { blockedId: user._id }] }),
    GroupMember.deleteMany({ userId: user._id }),
    Status.deleteMany({ userId: user._id }),
    StatusView.deleteMany({ viewerId: user._id }),
    Notification.deleteMany({ userId: user._id }),
    User.deleteOne({ _id: user._id }),
  ]);

  return ok(res, null, 'Account and associated user records permanently deleted.');
}
