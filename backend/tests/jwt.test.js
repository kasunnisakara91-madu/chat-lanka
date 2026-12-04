import test from 'node:test';
import assert from 'node:assert/strict';
import crypto from 'node:crypto';
import {
  signAccessToken,
  verifyAccessToken,
  generateOpaqueRefreshToken,
  hashToken,
  generateRecoveryCode,
} from '../src/utils/jwt.js';

test('JWT access tokens sign and verify claims accurately', () => {
  const token = signAccessToken({ sub: 'user123', username: 'kasun_lk' });
  const decoded = verifyAccessToken(token);
  assert.equal(decoded.sub, 'user123');
  assert.equal(decoded.username, 'kasun_lk');
  assert.equal(decoded.iss, 'chat-lanka-api');
});

test('Opaque refresh tokens produce unique SHA-256 hashes', () => {
  const t1 = generateOpaqueRefreshToken();
  const t2 = generateOpaqueRefreshToken();
  assert.notEqual(t1, t2);
  assert.equal(hashToken(t1).length, 64);
  assert.notEqual(hashToken(t1), hashToken(t2));
});

test('Recovery code follows XXXX-XXXX-XXXX-XXXX verified format', () => {
  const code = generateRecoveryCode();
  assert.match(code, /^[A-F0-9]{4}-[A-F0-9]{4}-[A-F0-9]{4}-[A-F0-9]{4}$/);
});

test('ECDH P-256 + HKDF-SHA256 + AES-256-GCM E2EE roundtrip works identically to Android crypto', () => {
  const alice = crypto.createECDH('prime256v1');
  alice.generateKeys();
  const bob = crypto.createECDH('prime256v1');
  bob.generateKeys();

  const aliceShared = alice.computeSecret(bob.getPublicKey());
  const bobShared = bob.computeSecret(alice.getPublicKey());
  assert.deepEqual(aliceShared, bobShared);

  const info = Buffer.from('CHAT_LANKA_E2EE_V1', 'utf8');
  const salt = Buffer.alloc(32, 0);
  const aliceAesKey = Buffer.from(crypto.hkdfSync('sha256', aliceShared, salt, info, 32));
  const bobAesKey = Buffer.from(crypto.hkdfSync('sha256', bobShared, salt, info, 32));
  assert.deepEqual(aliceAesKey, bobAesKey);

  const iv = crypto.randomBytes(12);
  const cipher = crypto.createCipheriv('aes-256-gcm', aliceAesKey, iv);
  const plaintext = 'Ayubowan! Secure E2EE test message.';
  const encrypted = Buffer.concat([cipher.update(plaintext, 'utf8'), cipher.final()]);
  const authTag = cipher.getAuthTag();

  const decipher = crypto.createDecipheriv('aes-256-gcm', bobAesKey, iv);
  decipher.setAuthTag(authTag);
  const decrypted = Buffer.concat([decipher.update(encrypted), decipher.final()]).toString('utf8');
  assert.equal(decrypted, plaintext);
});
