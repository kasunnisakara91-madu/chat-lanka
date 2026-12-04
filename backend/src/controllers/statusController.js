import { Status, StatusView, Contact, BlockedUser } from '../models/index.js';
import { uploadPrivateMediaBuffer, getSignedMediaUrl, deleteMediaAsset } from '../config/cloudinary.js';
import { fail, ok } from '../utils/response.js';

export async function createStatus(req, res) {
  const { type = 'text', textContent = '', backgroundColor = '#0D2038', caption = '', privacy = 'contacts', excludedUsers = [] } = req.body;

  let mediaUrl = '';
  let mediaPublicId = '';

  if (req.file) {
    const resourceType = req.file.mimetype.startsWith('video/') ? 'video' : 'image';
    const uploaded = await uploadPrivateMediaBuffer(req.file.buffer, {
      folder: `status/${req.userId}`,
      resourceType,
      mimeType: req.file.mimetype,
    });
    mediaPublicId = uploaded.publicId;
    mediaUrl = getSignedMediaUrl(uploaded.publicId, resourceType, 24 * 3600) || '';
  } else if (type !== 'text') {
    return fail(res, 'Photo or video status requires a media upload.', 400);
  } else if (!textContent.trim()) {
    return fail(res, 'Text status cannot be empty.', 400);
  }

  const status = await Status.create({
    userId: req.user._id,
    type: req.file ? (req.file.mimetype.startsWith('video/') ? 'video' : 'image') : type,
    textContent: textContent.trim(),
    backgroundColor,
    mediaUrl,
    mediaPublicId,
    caption: caption.trim(),
    privacy,
    excludedUsers,
    expiresAt: new Date(Date.now() + 24 * 60 * 60 * 1000),
  });

  return ok(res, status, 'Status posted (expires in 24 hours).', 201);
}

export async function getStatusFeed(req, res) {
  const now = new Date();
  const [contacts, blocked] = await Promise.all([
    Contact.find({ ownerId: req.user._id }).select('contactUserId'),
    BlockedUser.find({ $or: [{ blockerId: req.user._id }, { blockedId: req.user._id }] }),
  ]);

  const contactIds = contacts.map((c) => c.contactUserId);
  const blockedIds = new Set();
  for (const b of blocked) {
    blockedIds.add(b.blockerId.toString());
    blockedIds.add(b.blockedId.toString());
  }
  blockedIds.delete(req.userId);

  const visibleStatuses = await Status.find({
    expiresAt: { $gt: now },
    excludedUsers: { $ne: req.user._id },
    userId: { $nin: Array.from(blockedIds) },
    $or: [
      { userId: req.user._id },
      { privacy: 'all' },
      { privacy: 'contacts', userId: { $in: contactIds } },
      { privacy: 'exclude', userId: { $in: contactIds } },
    ],
  })
    .populate('userId', 'username displayName profilePicture privacySettings')
    .sort({ createdAt: -1 });

  const myViews = await StatusView.find({
    viewerId: req.user._id,
    statusId: { $in: visibleStatuses.map((s) => s._id) },
  }).select('statusId');
  const viewedSet = new Set(myViews.map((v) => v.statusId.toString()));

  return ok(
    res,
    visibleStatuses.map((s) => ({
      id: s._id.toString(),
      user: s.userId.toPublicProfile(),
      type: s.type,
      textContent: s.textContent,
      backgroundColor: s.backgroundColor,
      mediaUrl: s.mediaUrl,
      caption: s.caption,
      privacy: s.privacy,
      viewsCount: s.viewsCount,
      hasViewed: viewedSet.has(s._id.toString()),
      createdAt: s.createdAt,
      expiresAt: s.expiresAt,
      isMine: s.userId._id.toString() === req.userId,
    }))
  );
}

export async function recordStatusView(req, res) {
  const status = await Status.findById(req.params.id);
  if (!status || status.expiresAt <= new Date()) {
    return fail(res, 'Status has expired or does not exist.', 404);
  }

  if (status.userId.toString() !== req.userId) {
    const result = await StatusView.updateOne(
      { statusId: status._id, viewerId: req.user._id },
      { $setOnInsert: { viewedAt: new Date(), expiresAt: status.expiresAt } },
      { upsert: true }
    );
    if (result.upsertedCount > 0) {
      await Status.updateOne({ _id: status._id }, { $inc: { viewsCount: 1 } });
    }
  }

  return ok(res, null, 'View recorded.');
}

export async function getStatusViewers(req, res) {
  const status = await Status.findOne({ _id: req.params.id, userId: req.user._id });
  if (!status) return fail(res, 'Status not found or access denied.', 404);

  const views = await StatusView.find({ statusId: status._id })
    .populate('viewerId', 'username displayName profilePicture privacySettings')
    .sort({ viewedAt: -1 });

  return ok(
    res,
    views
      .filter((v) => v.viewerId)
      .map((v) => ({
        viewedAt: v.viewedAt,
        user: v.viewerId.toPublicProfile(),
      }))
  );
}

export async function deleteStatus(req, res) {
  const status = await Status.findOne({ _id: req.params.id, userId: req.user._id });
  if (!status) return fail(res, 'Status not found.', 404);

  if (status.mediaPublicId) {
    await deleteMediaAsset(status.mediaPublicId, status.type === 'video' ? 'video' : 'image').catch(() => {});
  }
  await Promise.all([
    StatusView.deleteMany({ statusId: status._id }),
    Status.deleteOne({ _id: status._id }),
  ]);

  return ok(res, null, 'Status deleted.');
}
