import crypto from 'node:crypto';
import dotenv from 'dotenv';

dotenv.config();

// Ephemeral in-memory fallback for dev/test when env secrets aren't provided yet.
const fallbackAccessSecret = crypto.randomBytes(32).toString('hex');
const fallbackRefreshSecret = crypto.randomBytes(32).toString('hex');

export const env = {
  port: Number(process.env.PORT || 3000),
  nodeEnv: process.env.NODE_ENV || 'development',
  mongodbUri: process.env.MONGODB_URI || '',
  jwtAccessSecret: process.env.JWT_ACCESS_SECRET || fallbackAccessSecret,
  jwtRefreshSecret: process.env.JWT_REFRESH_SECRET || fallbackRefreshSecret,
  jwtAccessExpiresIn: process.env.JWT_ACCESS_EXPIRES_IN || '15m',
  jwtRefreshExpiresInDays: Number(process.env.JWT_REFRESH_DAYS || 30),
  cloudinaryCloudName: process.env.CLOUDINARY_CLOUD_NAME || '',
  cloudinaryApiKey: process.env.CLOUDINARY_API_KEY || '',
  cloudinaryApiSecret: process.env.CLOUDINARY_API_SECRET || '',
  clientUrl: process.env.CLIENT_URL || '',
  turnServerUrl: process.env.TURN_SERVER_URL || '',
  turnUsername: process.env.TURN_USERNAME || '',
  turnPassword: process.env.TURN_PASSWORD || '',
};

export function validateStartupEnv() {
  const warnings = [];
  if (!env.mongodbUri) {
    warnings.push('MONGODB_URI is not set.');
  }
  if (!process.env.JWT_ACCESS_SECRET || !process.env.JWT_REFRESH_SECRET) {
    warnings.push('JWT secrets not set in environment; using ephemeral runtime secrets (sessions reset on restart).');
  }
  if (!env.cloudinaryCloudName || !env.cloudinaryApiKey || !env.cloudinaryApiSecret) {
    warnings.push('Cloudinary credentials incomplete; media upload endpoints will reject uploads until configured.');
  }
  if (!env.turnServerUrl) {
    warnings.push('TURN_SERVER_URL is not set; WebRTC calls will rely on STUN only (symmetric NAT traversal may fail).');
  }
  return warnings;
}
