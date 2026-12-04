import { v2 as cloudinary } from 'cloudinary';
import { env } from './env.js';

let configured = false;

export function configureCloudinary() {
  if (env.cloudinaryCloudName && env.cloudinaryApiKey && env.cloudinaryApiSecret) {
    cloudinary.config({
      cloud_name: env.cloudinaryCloudName,
      api_key: env.cloudinaryApiKey,
      api_secret: env.cloudinaryApiSecret,
      secure: true,
    });
    configured = true;
  }
  return configured;
}

export function isCloudinaryConfigured() {
  return configured;
}

export async function uploadPrivateMediaBuffer(buffer, { folder, resourceType = 'auto', mimeType }) {
  if (!configured) {
    throw new Error('Cloudinary media service is not configured on the server.');
  }

  return new Promise((resolve, reject) => {
    const stream = cloudinary.uploader.upload_stream(
      {
        folder: `chat_lanka/${folder}`,
        resource_type: resourceType,
        type: 'authenticated',
        overwrite: false,
        use_filename: false,
        unique_filename: true,
        context: mimeType ? `mime=${mimeType}` : undefined,
      },
      (error, result) => {
        if (error) return reject(error);
        return resolve({
          publicId: result.public_id,
          resourceType: result.resource_type,
          bytes: result.bytes,
          format: result.format,
          duration: result.duration || 0,
        });
      }
    );
    stream.end(buffer);
  });
}

export function getSignedMediaUrl(publicId, resourceType = 'image', ttlSeconds = 3600) {
  if (!configured || !publicId) return null;
  const expiresAt = Math.floor(Date.now() / 1000) + ttlSeconds;
  return cloudinary.url(publicId, {
    type: 'authenticated',
    resource_type: resourceType,
    sign_url: true,
    expires_at: expiresAt,
    secure: true,
  });
}

export async function deleteMediaAsset(publicId, resourceType = 'image') {
  if (!configured || !publicId) return null;
  return cloudinary.uploader.destroy(publicId, {
    type: 'authenticated',
    resource_type: resourceType,
    invalidate: true,
  });
}
