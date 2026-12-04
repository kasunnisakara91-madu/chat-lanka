import test from 'node:test';
import assert from 'node:assert/strict';
import { normalizePhoneE164 } from '../src/utils/phone.js';

test('normalizePhoneE164 normalizes local Sri Lankan mobile numbers to +94 E.164', () => {
  const result = normalizePhoneE164('077 123 4567', 'LK');
  assert.ok(result);
  assert.equal(result.e164, '+94771234567');
  assert.equal(result.countryCode, 'LK');
  assert.equal(result.callingCode, '+94');
});

test('normalizePhoneE164 accepts already-formatted international numbers', () => {
  const result = normalizePhoneE164('+1 (415) 555-2671', 'US');
  assert.ok(result);
  assert.equal(result.e164, '+14155552671');
  assert.equal(result.callingCode, '+1');
});

test('normalizePhoneE164 rejects invalid or malformed phone numbers', () => {
  assert.equal(normalizePhoneE164('123', 'LK'), null);
  assert.equal(normalizePhoneE164('not-a-phone', 'LK'), null);
  assert.equal(normalizePhoneE164('', 'LK'), null);
});
