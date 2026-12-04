import { User, Contact, BlockedUser, EncryptionKey } from '../models/index.js';
import { uploadPrivateMediaBuffer, getSignedMediaUrl, deleteMediaAsset } from '../config/cloudinary.js';
import { normalizePhoneE164 } from '../utils/phone.js';
import { fail, ok } from '../utils/response.js';

function escapeRegex(value) {
  return value.replace(/[.*+?^${}()|[\]\\]/g, '\\$&');
}

export async function getMyProfile(req, res) {
  return ok(res, req.user.toPublicProfile({ includePhone: true }));
}

export async function updateProfile(req, res) {
  const { displayName, username, about, privacySettings } = req.body;
  const user = req.user;

  if (username !== undefined) {
    const cleanUsername = username.toLowerCase().trim();
    if (cleanUsername !== user.username) {
      const taken = await User.exists({ username: cleanUsername, _id: { $ne: user._id } });
      if (taken) return fail(res, 'Username is already taken.', 409);
      user.username = cleanUsername;
    }
  }

  if (displayName !== undefined) user.displayName = displayName.trim();
  if (about !== undefined) user.about = about.trim();
  if (privacySettings) {
    user.privacySettings = {
      ...user.privacySettings.toObject(),
      ...privacySettings,
    };
  }

  await user.save();
  return ok(res, user.toPublicProfile({ includePhone: true }), 'Profile updated.');
}

export async function uploadProfileAvatar(req, res) {
  if (!req.file) {
    return fail(res, 'Please select an image file.', 400);
  }
  if (!req.file.mimetype.startsWith('image/')) {
    return fail(res, 'Profile picture must be an image.', 400);
  }

  const uploaded = await uploadPrivateMediaBuffer(req.file.buffer, {
    folder: `avatars/${req.userId}`,
    resourceType: 'image',
    mimeType: req.file.mimetype,
  });

  if (req.user.profilePicture?.publicId) {
    await deleteMediaAsset(req.user.profilePicture.publicId, 'image').catch(() => {});
  }

  const signedUrl = getSignedMediaUrl(uploaded.publicId, 'image', 7 * 24 * 3600);
  req.user.profilePicture = {
    url: signedUrl || '',
    publicId: uploaded.publicId,
  };
  await req.user.save();

  return ok(res, req.user.toPublicProfile({ includePhone: true }), 'Profile photo updated.');
}

export async function searchUsers(req, res) {
  const { q = '', countryCode = 'LK' } = req.validatedQuery;
  const query = q.trim();
  if (query.length < 2) {
    return fail(res, 'Enter at least 2 characters or a phone number to search.', 400);
  }

  const blockedDocs = await BlockedUser.find({
    $or: [{ blockerId: req.user._id }, { blockedId: req.user._id }],
  }).select('blockerId blockedId');

  const excludedIds = new Set([req.userId]);
  for (const b of blockedDocs) {
    excludedIds.add(b.blockerId.toString());
    excludedIds.add(b.blockedId.toString());
  }

  const normalizedPhone = normalizePhoneE164(query, countryCode);
  let users = [];

  if (normalizedPhone) {
    const exactUser = await User.findOne({
      phoneNumber: normalizedPhone.e164,
      _id: { $nin: Array.from(excludedIds) },
    });
    if (exactUser) users = [exactUser];
  } else {
    const safePrefix = new RegExp(`^${escapeRegex(query)}`, 'i');
    users = await User.find({
      _id: { $nin: Array.from(excludedIds) },
      $or: [{ username: safePrefix }, { displayName: safePrefix }],
    })
      .limit(15)
      .select('username displayName profilePicture about isOnline lastSeen privacySettings phoneNumber');
  }

  const results = users.map((u) =>
    u.toPublicProfile({
      includePhone: Boolean(normalizedPhone) || u.privacySettings?.phoneVisibility === 'everyone',
    })
  );

  return ok(res, results);
}

export async function getContacts(req, res) {
  const contacts = await Contact.find({ ownerId: req.user._id })
    .populate('contactUserId', 'username displayName profilePicture about isOnline lastSeen privacySettings phoneNumber')
    .sort({ createdAt: -1 });

  const formatted = contacts
    .filter((c) => c.contactUserId)
    .map((c) => ({
      id: c._id.toString(),
      nickname: c.nickname,
      user: c.contactUserId.toPublicProfile({
        includePhone: c.contactUserId.privacySettings?.phoneVisibility !== 'nobody',
      }),
    }));

  return ok(res, formatted);
}

export async function addOrSyncContacts(req, res) {
  const { phoneNumbers = [], countryCode = 'LK', nickname = '' } = req.body;
  const normalizedList = phoneNumbers
    .map((raw) => normalizePhoneE164(raw, countryCode)?.e164)
    .filter(Boolean);

  if (normalizedList.length === 0) {
    return fail(res, 'No valid E.164 phone numbers provided.', 400);
  }

  const matchedUsers = await User.find({
    phoneNumber: { $in: normalizedList },
    _id: { $ne: req.user._id },
  });

  const savedContacts = [];
  for (const matched of matchedUsers) {
    const doc = await Contact.findOneAndUpdate(
      { ownerId: req.user._id, contactUserId: matched._id },
      {
        phoneNumber: matched.phoneNumber,
        ...(nickname ? { nickname } : {}),
      },
      { upsert: true, new: true }
    );
    savedContacts.push({
      id: doc._id.toString(),
      nickname: doc.nickname,
      user: matched.toPublicProfile({ includePhone: true }),
    });
  }

  return ok(res, savedContacts, `Synced ${savedContacts.length} registered CHAT LANKA contact(s).`);
}

export async function removeContact(req, res) {
  await Contact.deleteOne({ _id: req.params.id, ownerId: req.user._id });
  return ok(res, null, 'Contact removed.');
}

export async function getBlockedUsers(req, res) {
  const blocked = await BlockedUser.find({ blockerId: req.user._id })
    .populate('blockedId', 'username displayName profilePicture about privacySettings')
    .sort({ createdAt: -1 });

  return ok(
    res,
    blocked
      .filter((b) => b.blockedId)
      .map((b) => ({
        id: b._id.toString(),
        reason: b.reason,
        createdAt: b.createdAt,
        user: b.blockedId.toPublicProfile(),
      }))
  );
}

export async function blockUser(req, res) {
  const { targetUserId, reason = '' } = req.body;
  if (targetUserId === req.userId) {
    return fail(res, 'You cannot block yourself.', 400);
  }

  const target = await User.exists({ _id: targetUserId });
  if (!target) return fail(res, 'User not found.', 404);

  const doc = await BlockedUser.findOneAndUpdate(
    { blockerId: req.user._id, blockedId: targetUserId },
    { reason },
    { upsert: true, new: true }
  );

  return ok(res, { id: doc._id.toString(), blockedUserId: targetUserId }, 'User blocked.');
}

export async function unblockUser(req, res) {
  const { targetUserId } = req.params;
  await BlockedUser.deleteOne({ blockerId: req.user._id, blockedId: targetUserId });
  return ok(res, null, 'User unblocked.');
}

export async function upsertEncryptionKey(req, res) {
  const { deviceId = 'default', identityPublicKey, keyVersion = 1, algorithm } = req.body;
  const key = await EncryptionKey.findOneAndUpdate(
    { userId: req.user._id, deviceId },
    {
      identityPublicKey,
      keyVersion,
      ...(algorithm ? { algorithm } : {}),
    },
    { upsert: true, new: true }
  );

  return ok(res, {
    userId: req.userId,
    deviceId: key.deviceId,
    identityPublicKey: key.identityPublicKey,
    keyVersion: key.keyVersion,
    algorithm: key.algorithm,
  });
}

export async function getUserEncryptionKeys(req, res) {
  const keys = await EncryptionKey.find({ userId: req.params.userId }).sort({ updatedAt: -1 });
  return ok(
    res,
    keys.map((k) => ({
      userId: k.userId.toString(),
      deviceId: k.deviceId,
      identityPublicKey: k.identityPublicKey,
      keyVersion: k.keyVersion,
      algorithm: k.algorithm,
    }))
  );
}
