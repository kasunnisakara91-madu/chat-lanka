import { Report, User } from '../models/index.js';
import { fail, ok } from '../utils/response.js';

export async function createReport(req, res) {
  const { reportedUserId, conversationId = null, messageId = null, reason, details = '' } = req.body;
  if (reportedUserId === req.userId) {
    return fail(res, 'You cannot report yourself.', 400);
  }

  const targetExists = await User.exists({ _id: reportedUserId });
  if (!targetExists) return fail(res, 'Reported user does not exist.', 404);

  const report = await Report.create({
    reporterId: req.user._id,
    reportedUserId,
    conversationId,
    messageId,
    reason,
    details: details.trim(),
  });

  return ok(res, { id: report._id.toString(), status: report.status }, 'Report submitted for safety review.', 201);
}
