import { Router } from 'express';
import { z } from 'zod';
import { createReport } from '../controllers/reportController.js';
import { requireAuth } from '../middleware/auth.js';
import { validateBody } from '../middleware/validate.js';
import { asyncHandler } from '../utils/response.js';

const router = Router();
router.use(requireAuth);

const reportSchema = z.object({
  reportedUserId: z.string().min(12).max(64),
  conversationId: z.string().nullable().optional(),
  messageId: z.string().nullable().optional(),
  reason: z.enum(['spam', 'harassment', 'impersonation', 'inappropriate_content', 'scam', 'other']),
  details: z.string().max(500).optional(),
});

router.post('/', validateBody(reportSchema), asyncHandler(createReport));

export default router;
