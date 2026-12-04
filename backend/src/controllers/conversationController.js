import { Conversation, Message, User, BlockedUser } from '../models/index.js';
import { fail, ok } from '../utils/response.js';

export async function listConversations(req, res) {
  const page = Math.max(1, Number(req.query.page || 1));
  const limit = Math.min(50, Math.max(1, Number(req.query.limit || 25)));
  const includeArchived = req.query.archived === 'true';

  const filter = {
    participants: req.user._id,
    ...(includeArchived ? {} : { archivedBy: { $ne: req.user._id } }),
  };

  const conversations = await Conversation.find(filter)
    .populate('participants', 'username displayName profilePicture isOnline lastSeen privacySettings')
    .populate('groupId', 'name description avatarUrl admins settings')
    .populate('lastMessage')
    .sort({ lastMessageAt: -1 })
    .skip((page - 1) * limit)
    .limit(limit);

  const items = conversations.map((c) => {
    const isPinned = c.pinnedBy.some((id) => id.toString() === req.userId);
    const isArchived = c.archivedBy.some((id) => id.toString() === req.userId);
    const muteEntry = c.mutedBy.find((m) => m.userId.toString() === req.userId);
    const isMuted = Boolean(muteEntry && (!muteEntry.mutedUntil || muteEntry.mutedUntil > new Date()));
    const unreadCount = Number(c.unreadCounts?.get(req.userId) || 0);

    return {
      id: c._id.toString(),
      type: c.type,
      participants: c.participants.map((p) => p.toPublicProfile()),
      group: c.groupId
        ? {
            id: c.groupId._id.toString(),
            name: c.groupId.name,
            description: c.groupId.description,
            avatarUrl: c.groupId.avatarUrl,
            admins: c.groupId.admins.map((a) => a.toString()),
            settings: c.groupId.settings,
          }
        : null,
      lastMessage: c.lastMessage,
      lastMessageAt: c.lastMessageAt,
      isPinned,
      isArchived,
      isMuted,
      unreadCount,
    };
  });

  // Sort pinned conversations to top while preserving lastMessageAt order
  items.sort((a, b) => Number(b.isPinned) - Number(a.isPinned));

  return ok(res, items, 'Conversations fetched.', 200, { page, limit });
}

export async function createOrGetPrivateConversation(req, res) {
  const { targetUserId } = req.body;
  if (targetUserId === req.userId) {
    return fail(res, 'Cannot start a conversation with yourself.', 400);
  }

  const targetUser = await User.findById(targetUserId);
  if (!targetUser) return fail(res, 'Recipient user not found.', 404);

  const isBlocked = await BlockedUser.exists({
    $or: [
      { blockerId: req.user._id, blockedId: targetUserId },
      { blockerId: targetUserId, blockedId: req.user._id },
    ],
  });
  if (isBlocked) {
    return fail(res, 'Cannot start conversation due to block settings.', 403);
  }

  const pair = [req.userId, targetUserId].sort();
  const privatePairKey = `${pair[0]}_${pair[1]}`;

  let conversation = await Conversation.findOne({ privatePairKey })
    .populate('participants', 'username displayName profilePicture isOnline lastSeen privacySettings')
    .populate('lastMessage');

  if (!conversation) {
    conversation = await Conversation.create({
      type: 'private',
      participants: pair,
      privatePairKey,
      unreadCounts: { [pair[0]]: 0, [pair[1]]: 0 },
    });
    conversation = await conversation.populate(
      'participants',
      'username displayName profilePicture isOnline lastSeen privacySettings'
    );
  }

  return ok(res, {
    id: conversation._id.toString(),
    type: conversation.type,
    participants: conversation.participants.map((p) => p.toPublicProfile()),
    lastMessage: conversation.lastMessage,
    lastMessageAt: conversation.lastMessageAt,
    unreadCount: Number(conversation.unreadCounts?.get(req.userId) || 0),
  });
}

export async function togglePinConversation(req, res) {
  const conv = await Conversation.findOne({ _id: req.params.id, participants: req.user._id });
  if (!conv) return fail(res, 'Conversation not found.', 404);

  const idx = conv.pinnedBy.findIndex((id) => id.toString() === req.userId);
  if (idx >= 0) conv.pinnedBy.splice(idx, 1);
  else conv.pinnedBy.push(req.user._id);
  await conv.save();

  return ok(res, { isPinned: idx < 0 });
}

export async function toggleMuteConversation(req, res) {
  const conv = await Conversation.findOne({ _id: req.params.id, participants: req.user._id });
  if (!conv) return fail(res, 'Conversation not found.', 404);

  const idx = conv.mutedBy.findIndex((m) => m.userId.toString() === req.userId);
  let isMuted = false;
  if (idx >= 0) {
    conv.mutedBy.splice(idx, 1);
  } else {
    conv.mutedBy.push({ userId: req.user._id, mutedUntil: null });
    isMuted = true;
  }
  await conv.save();

  return ok(res, { isMuted });
}

export async function toggleArchiveConversation(req, res) {
  const conv = await Conversation.findOne({ _id: req.params.id, participants: req.user._id });
  if (!conv) return fail(res, 'Conversation not found.', 404);

  const idx = conv.archivedBy.findIndex((id) => id.toString() === req.userId);
  if (idx >= 0) conv.archivedBy.splice(idx, 1);
  else conv.archivedBy.push(req.user._id);
  await conv.save();

  return ok(res, { isArchived: idx < 0 });
}

export async function clearConversation(req, res) {
  const conv = await Conversation.findOne({ _id: req.params.id, participants: req.user._id });
  if (!conv) return fail(res, 'Conversation not found.', 404);

  conv.clearedAt.set(req.userId, new Date());
  conv.unreadCounts.set(req.userId, 0);
  await conv.save();

  await Message.updateMany(
    { conversationId: conv._id, deletedFor: { $ne: req.user._id } },
    { $addToSet: { deletedFor: req.user._id } }
  );

  return ok(res, null, 'Chat cleared.');
}
