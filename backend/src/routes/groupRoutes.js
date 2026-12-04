import { Router } from 'express';
import { z } from 'zod';
import {
  createGroup,
  listMyGroups,
  getGroupDetails,
  updateGroup,
  uploadGroupAvatar,
  addGroupMembers,
  removeGroupMember,
  toggleGroupAdmin,
  leaveGroup,
} from '../controllers/groupController.js';
import { requireAuth } from '../middleware/auth.js';
import { validateBody } from '../middleware/validate.js';
import { uploadMiddleware } from '../middleware/upload.js';
import { asyncHandler } from '../utils/response.js';

const router = Router();
router.use(requireAuth);

const createGroupSchema = z.object({
  name: z.string().min(1).max(80),
  description: z.string().max(400).optional(),
  memberIds: z.array(z.string().min(12).max(64)).max(256).optional(),
  settings: z
    .object({
      onlyAdminsCanMessage: z.boolean().optional(),
      onlyAdminsCanEditInfo: z.boolean().optional(),
      allowMemberInvite: z.boolean().optional(),
    })
    .optional(),
});

const updateGroupSchema = z.object({
  name: z.string().min(1).max(80).optional(),
  description: z.string().max(400).optional(),
  settings: z
    .object({
      onlyAdminsCanMessage: z.boolean().optional(),
      onlyAdminsCanEditInfo: z.boolean().optional(),
      allowMemberInvite: z.boolean().optional(),
    })
    .optional(),
});

const addMembersSchema = z.object({
  userIds: z.array(z.string().min(12).max(64)).min(1).max(100),
});

router.get('/', asyncHandler(listMyGroups));
router.post('/', validateBody(createGroupSchema), asyncHandler(createGroup));
router.get('/:id', asyncHandler(getGroupDetails));
router.patch('/:id', validateBody(updateGroupSchema), asyncHandler(updateGroup));
router.post('/:id/avatar', uploadMiddleware.single('avatar'), asyncHandler(uploadGroupAvatar));
router.post('/:id/members', validateBody(addMembersSchema), asyncHandler(addGroupMembers));
router.delete('/:id/members/:userId', asyncHandler(removeGroupMember));
router.patch('/:id/admins/:userId', asyncHandler(toggleGroupAdmin));
router.post('/:id/leave', asyncHandler(leaveGroup));

export default router;
