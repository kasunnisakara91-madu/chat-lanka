import { Conversation, Message, Group, BlockedUser } from '../models/index.js';
import { uploadPrivateMediaBuffer, getSignedMediaUrl } from '../config/cloudinary.js';
import { fail, ok } from '../utils/response.js';

export async function listMessages(req, res) {
  const { conversationId } = req.params;
  const page = Math.max(1, Number(req.query.page || 1));
  const limit = Math.min(60, Math.max(1, Number(req.query.limit || 30)));
  const search = (req.query.q || '').trim();

  const conv = await Conversation.findOne({ _id: conversationId, participants: req.user._id });
  if (!conv) return fail(res, 'Conversation not found or access denied.', 404);

  const clearedAt = conv.clearedAt?.get(req.userId);
  const filter = {
    conversationId: conv._id,
    deletedFor: { $ne: req.user._id },
    ...(clearedAt ? { createdAt: { $gt: clearedAt } } : {}),
    ...(search
      ? {
          $or: [
            { groupText: { $regex: search.replace(/[.*+?^${}()|[\]\\]/g, '\\$&'), $options: 'i' } },
            { fileName: { $regex: search.replace(/[.*+?^${}()|[\]\\]/g, '\\$&'), $options: 'i' } },
          ],
        }
      : {}),
  };

  const messages = await Message.find(filter)
    .populate('senderId', 'username displayName profilePicture')
    .populate('replyTo')
    .sort({ createdAt: -1 })
    .skip((page - 1) * limit)
    .limit(limit);

  // Mark unread count reset when opening page 1
  if (page === 1 && Number(conv.unreadCounts?.get(req.userId) || 0) > 0) {
    conv.unreadCounts.set(req.userId, 0);
    await conv.save();
  }

  return ok(res, messages.reverse(), 'Messages fetched.', 200, { page, limit });
}

export async function sendMessage(req, res) {
  const {
    conversationId,
    messageType = 'text',
    encryptedContent,
    groupText = '',
    mediaUrl = '',
    mediaPublicId = '',
    mediaMimeType = '',
    mediaSize = 0,
    mediaDurationMs = 0,
    fileName = '',
    replyTo = null,
    clientMessageId,
  } = req.body;

  const conv = await Conversation.findOne({ _id: conversationId, participants: req.user._id });
  if (!conv) return fail(res, 'Conversation not found or access denied.', 404);

  if (conv.type === 'private') {
    const otherId = conv.participants.find((id) => id.toString() !== req.userId);
    const blocked = await BlockedUser.exists({
      $or: [
        { blockerId: req.user._id, blockedId: otherId },
        { blockerId: otherId, blockedId: req.user._id },
      ],
    });
    if (blocked) return fail(res, 'Messaging is blocked between these users.', 403);

    if (messageType === 'text' && !encryptedContent?.ciphertext) {
      return fail(res, 'Private text messages must include end-to-end encryptedContent.', 400);
    }
  } else if (conv.type === 'group' && conv.groupId) {
    const group = await Group.findById(conv.groupId);
    if (group?.settings?.onlyAdminsCanMessage) {
      const isAdmin = group.admins.some((a) => a.toString() === req.userId);
      if (!isAdmin) return fail(res, 'Only group administrators can send messages.', 403);
    }
  }

  if (clientMessageId) {
    const existing = await Message.findOne({
      conversationId: conv._id,
      senderId: req.user._id,
      clientMessageId,
    });
    if (existing) {
      return ok(res, existing, 'Duplicate message deduplicated.');
    }
  }

  const message = await Message.create({
    conversationId: conv._id,
    senderId: req.user._id,
    clientMessageId,
    messageType,
    encryptedContent: encryptedContent || null,
    groupText: conv.type === 'group' ? groupText : '',
    mediaUrl,
    mediaPublicId,
    mediaMimeType,
    mediaSize,
    mediaDurationMs,
    fileName,
    replyTo,
  });

  conv.lastMessage = message._id;
  conv.lastMessageAt = message.createdAt;
  for (const participantId of conv.participants) {
    const pid = participantId.toString();
    if (pid !== req.userId) {
      const prev = Number(conv.unreadCounts.get(pid) || 0);
      conv.unreadCounts.set(pid, prev + 1);
    }
  }
  await conv.save();

  const populated = await message.populate('senderId', 'username displayName profilePicture');
  const io = req.app.get('io');
  if (io) {
    io.to(`conv:${conv._id}`).emit('new_message', populated);
  }

  return ok(res, populated, 'Message sent.', 201);
}

export async function editMessage(req, res) {
  const { encryptedContent, groupText } = req.body;
  const message = await Message.findOne({ _id: req.params.id, senderId: req.user._id });
  if (!message) return fail(res, 'Message not found or not authorized.', 404);
  if (message.deletedForAll) return fail(res, 'Deleted messages cannot be edited.', 400);

  if (encryptedContent) message.encryptedContent = encryptedContent;
  if (groupText !== undefined) message.groupText = groupText;
  message.editedAt = new Date();
  await message.save();

  const io = req.app.get('io');
  if (io) {
    io.to(`conv:${message.conversationId}`).emit('message_edited', message);
  }

  return ok(res, message, 'Message updated.');
}

export async function deleteMessage(req, res) {
  const forEveryone = req.query.forEveryone === 'true';
  const message = await Message.findById(req.params.id);
  if (!message) return fail(res, 'Message not found.', 404);

  const conv = await Conversation.findOne({ _id: message.conversationId, participants: req.user._id });
  if (!conv) return fail(res, 'Access denied.', 403);

  if (forEveryone) {
    if (message.senderId.toString() !== req.userId) {
      return fail(res, 'Only the sender can delete a message for everyone.', 403);
    }
    message.deletedForAll = true;
    message.encryptedContent = null;
    message.groupText = '';
    message.mediaUrl = '';
    await message.save();

    const io = req.app.get('io');
    if (io) {
      io.to(`conv:${message.conversationId}`).emit('message_deleted', {
        messageId: message._id.toString(),
        conversationId: message.conversationId.toString(),
        forEveryone: true,
      });
    }
  } else {
    await Message.updateOne({ _id: message._id }, { $addToSet: { deletedFor: req.user._id } });
  }

  return ok(res, null, 'Message deleted.');
}

export async function reactToMessage(req, res) {
  const { emoji } = req.body;
  const message = await Message.findById(req.params.id);
  if (!message) return fail(res, 'Message not found.', 404);

  const conv = await Conversation.findOne({ _id: message.conversationId, participants: req.user._id });
  if (!conv) return fail(res, 'Access denied.', 403);

  const existingIdx = message.reactions.findIndex((r) => r.userId.toString() === req.userId);
  if (existingIdx >= 0) {
    if (message.reactions[existingIdx].emoji === emoji) {
      message.reactions.splice(existingIdx, 1);
    } else {
      message.reactions[existingIdx].emoji = emoji;
    }
  } else {
    message.reactions.push({ userId: req.user._id, emoji });
  }
  await message.save();

  const io = req.app.get('io');
  if (io) {
    io.to(`conv:${message.conversationId}`).emit('message_reaction', {
      messageId: message._id.toString(),
      reactions: message.reactions,
    });
  }

  return ok(res, message.reactions, 'Reaction updated.');
}

export async function forwardMessage(req, res) {
  const { targetConversationId } = req.body;
  const original = await Message.findById(req.params.id);
  if (!original || original.deletedForAll) {
    return fail(res, 'Original message unavailable.', 404);
  }

  const [srcConv, dstConv] = await Promise.all([
    Conversation.findOne({ _id: original.conversationId, participants: req.user._id }),
    Conversation.findOne({ _id: targetConversationId, participants: req.user._id }),
  ]);
  if (!srcConv || !dstConv) return fail(res, 'Conversation access denied.', 403);

  const forwarded = await Message.create({
    conversationId: dstConv._id,
    senderId: req.user._id,
    messageType: original.messageType,
    encryptedContent: req.body.encryptedContent || original.encryptedContent,
    groupText: dstConv.type === 'group' ? original.groupText : '',
    mediaUrl: original.mediaUrl,
    mediaPublicId: original.mediaPublicId,
    mediaMimeType: original.mediaMimeType,
    mediaSize: original.mediaSize,
    mediaDurationMs: original.mediaDurationMs,
    fileName: original.fileName,
    forwardedFrom: original._id,
  });

  dstConv.lastMessage = forwarded._id;
  dstConv.lastMessageAt = forwarded.createdAt;
  await dstConv.save();

  const io = req.app.get('io');
  if (io) {
    io.to(`conv:${dstConv._id}`).emit('new_message', forwarded);
  }

  return ok(res, forwarded, 'Message forwarded.', 201);
}

export async function uploadChatMedia(req, res) {
  if (!req.file) {
    return fail(res, 'No media file attached.', 400);
  }

  const mime = req.file.mimetype;
  let resourceType = 'raw';
  if (mime.startsWith('image/')) resourceType = 'image';
  else if (mime.startsWith('video/') || mime.startsWith('audio/')) resourceType = 'video';

  const uploaded = await uploadPrivateMediaBuffer(req.file.buffer, {
    folder: `messages/${req.userId}`,
    resourceType,
    mimeType: mime,
  });

  const signedUrl = getSignedMediaUrl(uploaded.publicId, uploaded.resourceType, 24 * 3600);

  return ok(
    res,
    {
      mediaUrl: signedUrl,
      mediaPublicId: uploaded.publicId,
      mediaMimeType: mime,
      mediaSize: uploaded.bytes,
      mediaDurationMs: Math.round((uploaded.duration || 0) * 1000),
      fileName: req.file.originalname,
    },
    'Media uploaded securely.',
    201
  );
}
