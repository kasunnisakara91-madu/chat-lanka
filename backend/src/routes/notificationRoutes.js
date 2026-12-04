import { Router } from 'express';
import { z } from 'zod';
import { getNotifications, markNotificationRead, registerDevice } from '../controllers/notificationController.js';
import { requireAuth } from '../middleware/auth.js';
import { validateBody } from '../middleware/validate.js';
import { asyncHandler } from '../utils/response.js';

const router = Router();
router.use(requireAuth);

const registerDeviceSchema = z.object({
  deviceId: z.string().min(1).max(128),
  deviceName: z.string().max(100).optional(),
  pushToken: z.string().max(512).optional(),
  pushProvider: z.enum(['fcm_transport', 'ntfy', 'polling']).optional(),
});

router.get('/', asyncHandler(getNotifications));
router.patch('/:id/read', asyncHandler(markNotificationRead));
router.post('/register-device', validateBody(registerDeviceSchema), asyncHandler(registerDevice));

export default router;
