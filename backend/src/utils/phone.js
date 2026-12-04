import { parsePhoneNumberFromString } from 'libphonenumber-js';

/**
 * Normalizes a phone number into strict E.164 format (e.g., +94771234567).
 * Rejects invalid or unparseable numbers rather than guessing.
 */
export function normalizePhoneE164(rawPhone, defaultRegion = 'LK') {
  if (typeof rawPhone !== 'string') return null;
  const cleaned = rawPhone.trim().replace(/[\s()-]/g, '');
  if (!cleaned) return null;

  const parsed = parsePhoneNumberFromString(cleaned, defaultRegion);
  if (!parsed || !parsed.isValid()) {
    return null;
  }

  return {
    e164: parsed.number,
    countryCode: parsed.country || defaultRegion,
    callingCode: `+${parsed.countryCallingCode}`,
  };
}
