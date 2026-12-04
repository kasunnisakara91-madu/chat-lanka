import { Router } from 'express';
import { z } from 'zod';
import { getCallHistory, createCallRecord, getIceConfig } from '../controllers/callController.js';
import { requireAuth } from '../middleware/auth.js';
import { validateBody } from '../middleware/validate.js';
import { asyncHandler } from '../utils/response.js';

const router = Router();
router.use(requireAuth);

const createCallSchema = z.object({
  calleeId: z.string().min(12).max(64),
  conversationId: z.string().nullable().optional(),
  callType: z.enum(['voice', 'video']),
});

router.get('/', asyncHandler(getCallHistory));
router.get('/ice-servers', asyncHandler(getIceConfig));
router.post('/', validateBody(createCallSchema), asyncHandler(createCallRecord));

export default router;
