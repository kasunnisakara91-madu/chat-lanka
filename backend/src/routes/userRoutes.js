import { Router } from 'express';
import { z } from 'zod';
import {
  getMyProfile,
  updateProfile,
  uploadProfileAvatar,
  searchUsers,
  getContacts,
  addOrSyncContacts,
  removeContact,
  getBlockedUsers,
  blockUser,
  unblockUser,
  upsertEncryptionKey,
  getUserEncryptionKeys,
} from '../controllers/userController.js';
import { requireAuth } from '../middleware/auth.js';
import { validateBody, validateQuery } from '../middleware/validate.js';
import { searchRateLimiter } from '../middleware/rateLimiter.js';
import { uploadMiddleware } from '../middleware/upload.js';
import { asyncHandler } from '../utils/response.js';

const router = Router();
router.use(requireAuth);

const searchQuerySchema = z.object({
  q: z.string().min(2).max(80),
  countryCode: z.string().min(2).max(4).default('LK'),
});

const updateProfileSchema = z.object({
  displayName: z.string().min(1).max(60).optional(),
  username: z.string().min(3).max(30).regex(/^[a-zA-Z0-9_]+$/).optional(),
  about: z.string().max(160).optional(),
  privacySettings: z
    .object({
      phoneVisibility: z.enum(['everyone', 'contacts', 'nobody']).optional(),
      lastSeenVisibility: z.enum(['everyone', 'contacts', 'nobody']).optional(),
      onlineVisibility: z.enum(['everyone', 'contacts', 'nobody']).optional(),
      profilePhotoVisibility: z.enum(['everyone', 'contacts', 'nobody']).optional(),
    })
    .optional(),
});

const contactsSchema = z.object({
  phoneNumbers: z.array(z.string().min(5).max(25)).min(1).max(200),
  countryCode: z.string().min(2).max(4).default('LK'),
  nickname: z.string().max(60).optional(),
});

const blockSchema = z.object({
  targetUserId: z.string().min(12).max(64),
  reason: z.string().max(200).optional(),
});

const encryptionKeySchema = z.object({
  deviceId: z.string().min(1).max(128).default('default'),
  identityPublicKey: z.string().min(16).max(2048),
  keyVersion: z.number().int().min(1).optional(),
  algorithm: z.string().max(80).optional(),
});

router.get('/search', searchRateLimiter, validateQuery(searchQuerySchema), asyncHandler(searchUsers));
router.get('/profile', asyncHandler(getMyProfile));
router.patch('/profile', validateBody(updateProfileSchema), asyncHandler(updateProfile));
router.post('/profile/avatar', uploadMiddleware.single('avatar'), asyncHandler(uploadProfileAvatar));
router.get('/contacts', asyncHandler(getContacts));
router.post('/contacts', validateBody(contactsSchema), asyncHandler(addOrSyncContacts));
router.delete('/contacts/:id', asyncHandler(removeContact));
router.get('/block', asyncHandler(getBlockedUsers));
router.post('/block', validateBody(blockSchema), asyncHandler(blockUser));
router.delete('/block/:targetUserId', asyncHandler(unblockUser));
router.post('/keys', validateBody(encryptionKeySchema), asyncHandler(upsertEncryptionKey));
router.get('/keys/:userId', asyncHandler(getUserEncryptionKeys));

export default router;
