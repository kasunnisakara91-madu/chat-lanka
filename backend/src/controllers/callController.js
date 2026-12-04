import { Call } from '../models/index.js';
import { buildIceServers } from '../services/iceConfig.js';
import { fail, ok } from '../utils/response.js';

export async function getCallHistory(req, res) {
  const calls = await Call.find({
    $or: [{ callerId: req.user._id }, { calleeIds: req.user._id }],
  })
    .populate('callerId', 'username displayName profilePicture privacySettings')
    .populate('calleeIds', 'username displayName profilePicture privacySettings')
    .sort({ createdAt: -1 })
    .limit(50);

  return ok(
    res,
    calls.map((c) => ({
      id: c._id.toString(),
      callType: c.callType,
      status: c.status,
      direction: c.callerId._id.toString() === req.userId ? 'outgoing' : 'incoming',
      caller: c.callerId.toPublicProfile(),
      callees: c.calleeIds.map((u) => u.toPublicProfile()),
      startedAt: c.startedAt,
      answeredAt: c.answeredAt,
      endedAt: c.endedAt,
      durationSeconds: c.durationSeconds,
    }))
  );
}

export async function createCallRecord(req, res) {
  const { calleeId, conversationId = null, callType } = req.body;
  if (calleeId === req.userId) return fail(res, 'Cannot call yourself.', 400);

  const call = await Call.create({
    callerId: req.user._id,
    calleeIds: [calleeId],
    conversationId,
    callType,
    status: 'ringing',
    startedAt: new Date(),
  });

  return ok(
    res,
    {
      callId: call._id.toString(),
      iceServers: buildIceServers(),
    },
    'Call initialized.',
    201
  );
}

export async function getIceConfig(req, res) {
  return ok(res, { iceServers: buildIceServers() });
}
