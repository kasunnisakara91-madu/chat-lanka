import { Router } from 'express';
import { z } from 'zod';
import {
  listConversations,
  createOrGetPrivateConversation,
  togglePinConversation,
  toggleMuteConversation,
  toggleArchiveConversation,
  clearConversation,
} from '../controllers/conversationController.js';
import { requireAuth } from '../middleware/auth.js';
import { validateBody } from '../middleware/validate.js';
import { asyncHandler } from '../utils/response.js';

const router = Router();
router.use(requireAuth);

const createPrivateSchema = z.object({
  targetUserId: z.string().min(12).max(64),
});

router.get('/', asyncHandler(listConversations));
router.post('/private', validateBody(createPrivateSchema), asyncHandler(createOrGetPrivateConversation));
router.patch('/:id/pin', asyncHandler(togglePinConversation));
router.patch('/:id/mute', asyncHandler(toggleMuteConversation));
router.patch('/:id/archive', asyncHandler(toggleArchiveConversation));
router.post('/:id/clear', asyncHandler(clearConversation));

export default router;
