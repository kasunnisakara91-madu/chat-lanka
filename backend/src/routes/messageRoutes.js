import { Router } from 'express';
import { z } from 'zod';
import {
  listMessages,
  sendMessage,
  editMessage,
  deleteMessage,
  reactToMessage,
  forwardMessage,
  uploadChatMedia,
} from '../controllers/messageController.js';
import { requireAuth } from '../middleware/auth.js';
import { validateBody } from '../middleware/validate.js';
import { uploadMiddleware } from '../middleware/upload.js';
import { asyncHandler } from '../utils/response.js';

const router = Router();
router.use(requireAuth);

const encryptedPayloadSchema = z.object({
  ciphertext: z.string().min(1).max(16000),
  iv: z.string().min(1).max(256),
  authTag: z.string().max(256).optional(),
  senderPublicKey: z.string().max(2048).optional(),
  keyVersion: z.number().int().min(1).optional(),
  algorithm: z.string().max(80).optional(),
});

const sendMessageSchema = z.object({
  conversationId: z.string().min(12).max(64),
  messageType: z.enum(['text', 'image', 'video', 'document', 'voice', 'system']).default('text'),
  encryptedContent: encryptedPayloadSchema.nullable().optional(),
  groupText: z.string().max(4000).optional(),
  mediaUrl: z.string().max(2000).optional(),
  mediaPublicId: z.string().max(500).optional(),
  mediaMimeType: z.string().max(128).optional(),
  mediaSize: z.number().nonnegative().optional(),
  mediaDurationMs: z.number().nonnegative().optional(),
  fileName: z.string().max(255).optional(),
  replyTo: z.string().nullable().optional(),
  clientMessageId: z.string().max(100).optional(),
});

const editMessageSchema = z.object({
  encryptedContent: encryptedPayloadSchema.optional(),
  groupText: z.string().max(4000).optional(),
});

const reactSchema = z.object({
  emoji: z.string().min(1).max(16),
});

const forwardSchema = z.object({
  targetConversationId: z.string().min(12).max(64),
  encryptedContent: encryptedPayloadSchema.optional(),
});

router.get('/:conversationId', asyncHandler(listMessages));
router.post('/', validateBody(sendMessageSchema), asyncHandler(sendMessage));
router.post('/upload', uploadMiddleware.single('file'), asyncHandler(uploadChatMedia));
router.patch('/:id', validateBody(editMessageSchema), asyncHandler(editMessage));
router.delete('/:id', asyncHandler(deleteMessage));
router.post('/:id/react', validateBody(reactSchema), asyncHandler(reactToMessage));
router.post('/:id/forward', validateBody(forwardSchema), asyncHandler(forwardMessage));

export default router;
