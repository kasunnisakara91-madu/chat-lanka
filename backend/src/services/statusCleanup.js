import { Status, StatusView } from '../models/index.js';
import { deleteMediaAsset } from '../config/cloudinary.js';

let cleanupTimer = null;

export async function purgeExpiredStatuses() {
  const now = new Date();
  const expired = await Status.find({ expiresAt: { $lte: now } }).select('_id mediaPublicId type');
  if (expired.length === 0) return 0;

  for (const item of expired) {
    if (item.mediaPublicId) {
      const resourceType = item.type === 'video' ? 'video' : 'image';
      await deleteMediaAsset(item.mediaPublicId, resourceType).catch(() => {});
    }
  }

  const expiredIds = expired.map((s) => s._id);
  await StatusView.deleteMany({ statusId: { $in: expiredIds } });
  const res = await Status.deleteMany({ _id: { $in: expiredIds } });
  return res.deletedCount || 0;
}

export function startStatusCleanupScheduler(intervalMs = 15 * 60 * 1000) {
  if (cleanupTimer) return cleanupTimer;
  cleanupTimer = setInterval(() => {
    purgeExpiredStatuses().catch((err) => {
      console.error('[Status Cleanup]', err?.message || err);
    });
  }, intervalMs);
  if (cleanupTimer.unref) cleanupTimer.unref();
  return cleanupTimer;
}

export function stopStatusCleanupScheduler() {
  if (cleanupTimer) {
    clearInterval(cleanupTimer);
    cleanupTimer = null;
  }
}
