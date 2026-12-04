import { Router } from 'express';
import {
  createStatus,
  getStatusFeed,
  recordStatusView,
  getStatusViewers,
  deleteStatus,
} from '../controllers/statusController.js';
import { requireAuth } from '../middleware/auth.js';
import { uploadMiddleware } from '../middleware/upload.js';
import { asyncHandler } from '../utils/response.js';

const router = Router();
router.use(requireAuth);

router.get('/', asyncHandler(getStatusFeed));
router.post('/', uploadMiddleware.single('media'), asyncHandler(createStatus));
router.post('/:id/view', asyncHandler(recordStatusView));
router.get('/:id/views', asyncHandler(getStatusViewers));
router.delete('/:id', asyncHandler(deleteStatus));

export default router;
