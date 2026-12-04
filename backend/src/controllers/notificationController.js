import { Notification, Device } from '../models/index.js';
import { ok } from '../utils/response.js';

export async function getNotifications(req, res) {
  const items = await Notification.find({ userId: req.user._id })
    .sort({ createdAt: -1 })
    .limit(50);
  return ok(res, items);
}

export async function markNotificationRead(req, res) {
  await Notification.updateOne({ _id: req.params.id, userId: req.user._id }, { $set: { isRead: true } });
  return ok(res, null, 'Notification marked as read.');
}

export async function registerDevice(req, res) {
  const { deviceId, deviceName = 'Android Device', pushToken = '', pushProvider = 'polling' } = req.body;
  const device = await Device.findOneAndUpdate(
    { userId: req.user._id, deviceId },
    { deviceName, pushToken, pushProvider, platform: 'android', lastActiveAt: new Date() },
    { upsert: true, new: true }
  );
  return ok(res, device, 'Device registered for notifications.');
}
