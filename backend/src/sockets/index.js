import { verifyAccessToken } from '../utils/jwt.js';
import { User, Conversation, Message, Call, Notification, BlockedUser } from '../models/index.js';
import { buildIceServers } from '../services/iceConfig.js';

export function registerSocketServer(io) {
  // JWT authentication middleware for all Socket.IO connections
  io.use(async (socket, next) => {
    try {
      const token =
        socket.handshake.auth?.token ||
        (socket.handshake.headers?.authorization || '').replace(/^Bearer\s+/i, '');
      if (!token) {
        return next(new Error('Authentication required.'));
      }
      const decoded = verifyAccessToken(token);
      const user = await User.findById(decoded.sub);
      if (!user) {
        return next(new Error('Account not found.'));
      }
      socket.userId = user._id.toString();
      socket.user = user;
      return next();
    } catch (_err) {
      return next(new Error('Invalid or expired socket token.'));
    }
  });

  io.on('connection', async (socket) => {
    const userId = socket.userId;
    socket.join(`user:${userId}`);

    await User.updateOne({ _id: userId }, { $set: { isOnline: true, lastSeen: new Date() } });
    io.emit('user_online', { userId, isOnline: true });

    const userConversations = await Conversation.find({ participants: userId }).select('_id');
    for (const conv of userConversations) {
      socket.join(`conv:${conv._id.toString()}`);
    }

    socket.on('join_conversations', async (payload = {}, ack) => {
      try {
        const ids = Array.isArray(payload.conversationIds) ? payload.conversationIds : [];
        const allowed = await Conversation.find({
          _id: { $in: ids },
          participants: userId,
        }).select('_id');

        for (const c of allowed) {
          socket.join(`conv:${c._id.toString()}`);
        }
        if (typeof ack === 'function') ack({ success: true, joined: allowed.length });
      } catch (err) {
        if (typeof ack === 'function') ack({ success: false, message: err.message });
      }
    });

    socket.on('send_message', async (payload = {}, ack) => {
      try {
        const {
          conversationId,
          messageType = 'text',
          encryptedContent = null,
          groupText = '',
          mediaUrl = '',
          mediaPublicId = '',
          mediaMimeType = '',
          mediaSize = 0,
          mediaDurationMs = 0,
          fileName = '',
          replyTo = null,
          clientMessageId,
        } = payload;

        const conv = await Conversation.findOne({ _id: conversationId, participants: userId });
        if (!conv) {
          if (typeof ack === 'function') ack({ success: false, message: 'Conversation not found.' });
          return;
        }

        if (conv.type === 'private') {
          const otherId = conv.participants.find((p) => p.toString() !== userId);
          const blocked = await BlockedUser.exists({
            $or: [
              { blockerId: userId, blockedId: otherId },
              { blockerId: otherId, blockedId: userId },
            ],
          });
          if (blocked) {
            if (typeof ack === 'function') ack({ success: false, message: 'Messaging blocked.' });
            return;
          }
          if (messageType === 'text' && !encryptedContent?.ciphertext) {
            if (typeof ack === 'function') {
              ack({ success: false, message: 'Private text message must include encryptedContent.' });
            }
            return;
          }
        }

        if (clientMessageId) {
          const existing = await Message.findOne({
            conversationId: conv._id,
            senderId: userId,
            clientMessageId,
          }).populate('senderId', 'username displayName profilePicture');
          if (existing) {
            if (typeof ack === 'function') ack({ success: true, data: existing, deduplicated: true });
            return;
          }
        }

        const msg = await Message.create({
          conversationId: conv._id,
          senderId: userId,
          clientMessageId,
          messageType,
          encryptedContent,
          groupText: conv.type === 'group' ? groupText : '',
          mediaUrl,
          mediaPublicId,
          mediaMimeType,
          mediaSize,
          mediaDurationMs,
          fileName,
          replyTo,
        });

        conv.lastMessage = msg._id;
        conv.lastMessageAt = msg.createdAt;
        for (const participantId of conv.participants) {
          const pid = participantId.toString();
          if (pid !== userId) {
            conv.unreadCounts.set(pid, Number(conv.unreadCounts.get(pid) || 0) + 1);
            await Notification.create({
              userId: pid,
              type: conv.type === 'group' ? 'group_message' : 'message',
              title: socket.user.displayName,
              bodyPreview: conv.type === 'private' ? 'Encrypted message' : `New ${messageType} message`,
              referenceId: conv._id.toString(),
            }).catch(() => {});
          }
        }
        await conv.save();

        const populated = await msg.populate('senderId', 'username displayName profilePicture');
        io.to(`conv:${conv._id.toString()}`).emit('new_message', populated);
        if (typeof ack === 'function') ack({ success: true, data: populated });
      } catch (err) {
        if (typeof ack === 'function') ack({ success: false, message: err.message });
      }
    });

    socket.on('message_delivered', async ({ messageId, conversationId } = {}) => {
      if (!messageId) return;
      await Message.updateOne(
        { _id: messageId, 'deliveredTo.userId': { $ne: userId } },
        { $push: { deliveredTo: { userId, deliveredAt: new Date() } } }
      ).catch(() => {});

      if (conversationId) {
        io.to(`conv:${conversationId}`).emit('message_delivered', {
          messageId,
          conversationId,
          userId,
          deliveredAt: new Date().toISOString(),
        });
      }
    });

    socket.on('message_seen', async ({ messageId, conversationId } = {}) => {
      if (!conversationId) return;
      const filter = messageId
        ? { _id: messageId, conversationId, 'seenBy.userId': { $ne: userId } }
        : { conversationId, senderId: { $ne: userId }, 'seenBy.userId': { $ne: userId } };

      await Message.updateMany(filter, {
        $push: { seenBy: { userId, seenAt: new Date() } },
      }).catch(() => {});

      const conv = await Conversation.findById(conversationId);
      if (conv) {
        conv.unreadCounts.set(userId, 0);
        await conv.save().catch(() => {});
      }

      io.to(`conv:${conversationId}`).emit('message_seen', {
        messageId: messageId || null,
        conversationId,
        userId,
        seenAt: new Date().toISOString(),
      });
    });

    socket.on('typing_start', ({ conversationId } = {}) => {
      if (!conversationId) return;
      socket.to(`conv:${conversationId}`).emit('typing_start', { conversationId, userId });
    });

    socket.on('typing_stop', ({ conversationId } = {}) => {
      if (!conversationId) return;
      socket.to(`conv:${conversationId}`).emit('typing_stop', { conversationId, userId });
    });

    // WebRTC Voice & Video Call Signaling
    socket.on('incoming_call', async ({ targetUserId, conversationId = null, callType = 'voice', sdpOffer = null } = {}, ack) => {
      try {
        if (!targetUserId || targetUserId === userId) {
          if (typeof ack === 'function') ack({ success: false, message: 'Invalid call target.' });
          return;
        }
        const blocked = await BlockedUser.exists({
          $or: [
            { blockerId: userId, blockedId: targetUserId },
            { blockerId: targetUserId, blockedId: userId },
          ],
        });
        if (blocked) {
          if (typeof ack === 'function') ack({ success: false, message: 'Call blocked.' });
          return;
        }

        const call = await Call.create({
          callerId: userId,
          calleeIds: [targetUserId],
          conversationId,
          callType,
          status: 'ringing',
          startedAt: new Date(),
        });

        const iceServers = buildIceServers();
        io.to(`user:${targetUserId}`).emit('incoming_call', {
          callId: call._id.toString(),
          caller: socket.user.toPublicProfile(),
          callType,
          sdpOffer,
          iceServers,
        });

        await Notification.create({
          userId: targetUserId,
          type: 'incoming_call',
          title: socket.user.displayName,
          bodyPreview: `Incoming ${callType} call`,
          referenceId: call._id.toString(),
        }).catch(() => {});

        if (typeof ack === 'function') {
          ack({ success: true, callId: call._id.toString(), iceServers });
        }
      } catch (err) {
        if (typeof ack === 'function') ack({ success: false, message: err.message });
      }
    });

    socket.on('call_accepted', async ({ callId, targetUserId, sdpAnswer = null } = {}) => {
      if (!callId) return;
      await Call.updateOne(
        { _id: callId },
        { $set: { status: 'accepted', answeredAt: new Date() } }
      ).catch(() => {});

      if (targetUserId) {
        io.to(`user:${targetUserId}`).emit('call_accepted', {
          callId,
          byUserId: userId,
          sdpAnswer,
        });
      }
    });

    socket.on('call_rejected', async ({ callId, targetUserId } = {}) => {
      if (!callId) return;
      await Call.updateOne(
        { _id: callId },
        { $set: { status: 'rejected', endedAt: new Date() } }
      ).catch(() => {});

      if (targetUserId) {
        io.to(`user:${targetUserId}`).emit('call_rejected', { callId, byUserId: userId });
      }
    });

    socket.on('call_ended', async ({ callId, targetUserId, missed = false } = {}) => {
      if (!callId) return;
      const call = await Call.findById(callId);
      if (call) {
        const endedAt = new Date();
        const durationSeconds = call.answeredAt
          ? Math.max(0, Math.round((endedAt.getTime() - call.answeredAt.getTime()) / 1000))
          : 0;
        call.status = missed || !call.answeredAt ? 'missed' : 'ended';
        call.endedAt = endedAt;
        call.durationSeconds = durationSeconds;
        await call.save().catch(() => {});
      }

      if (targetUserId) {
        io.to(`user:${targetUserId}`).emit('call_ended', { callId, byUserId: userId });
      }
    });

    socket.on('call_ice_candidate', ({ callId, targetUserId, candidate } = {}) => {
      if (!targetUserId || !candidate) return;
      io.to(`user:${targetUserId}`).emit('call_ice_candidate', {
        callId,
        fromUserId: userId,
        candidate,
      });
    });

    socket.on('disconnect', async () => {
      const sockets = await io.in(`user:${userId}`).fetchSockets();
      if (sockets.length === 0) {
        const lastSeen = new Date();
        await User.updateOne({ _id: userId }, { $set: { isOnline: false, lastSeen } }).catch(() => {});
        io.emit('user_offline', { userId, isOnline: false, lastSeen: lastSeen.toISOString() });
      }
    });
  });
}
