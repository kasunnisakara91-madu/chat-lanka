import { Router } from 'express';
import { z } from 'zod';
import {
  register,
  login,
  refresh,
  logout,
  forgotPassword,
  rotateRecoveryCode,
  deleteAccount,
} from '../controllers/authController.js';
import { requireAuth } from '../middleware/auth.js';
import { validateBody } from '../middleware/validate.js';
import { authRateLimiter } from '../middleware/rateLimiter.js';
import { asyncHandler } from '../utils/response.js';

const router = Router();

const registerSchema = z.object({
  countryCode: z.string().min(2).max(4).default('LK'),
  phoneNumber: z.string().min(6).max(20),
  username: z.string().min(3).max(30).regex(/^[a-zA-Z0-9_]+$/, 'Username can only contain letters, numbers, and underscores.'),
  displayName: z.string().min(1).max(60),
  password: z.string().min(8, 'Password must be at least 8 characters.').max(128),
  deviceId: z.string().max(128).optional(),
  deviceName: z.string().max(100).optional(),
  identityPublicKey: z.string().max(2048).optional(),
});

const loginSchema = z.object({
  countryCode: z.string().min(2).max(4).default('LK'),
  phoneNumber: z.string().min(6).max(20),
  password: z.string().min(1).max(128),
  deviceId: z.string().max(128).optional(),
  deviceName: z.string().max(100).optional(),
});

const refreshSchema = z.object({
  refreshToken: z.string().min(16),
  deviceId: z.string().max(128).optional(),
});

const forgotPasswordSchema = z.object({
  countryCode: z.string().min(2).max(4).default('LK'),
  phoneNumber: z.string().min(6).max(20),
  recoveryCode: z.string().min(8).max(32),
  newPassword: z.string().min(8).max(128),
});

const rotateRecoverySchema = z.object({
  currentPassword: z.string().min(1).max(128),
});

const deleteAccountSchema = z.object({
  password: z.string().min(1).max(128),
});

router.post('/register', authRateLimiter, validateBody(registerSchema), asyncHandler(register));
router.post('/login', authRateLimiter, validateBody(loginSchema), asyncHandler(login));
router.post('/refresh', authRateLimiter, validateBody(refreshSchema), asyncHandler(refresh));
router.post('/logout', requireAuth, asyncHandler(logout));
router.post('/forgot-password', authRateLimiter, validateBody(forgotPasswordSchema), asyncHandler(forgotPassword));
router.post('/recovery-code/rotate', requireAuth, validateBody(rotateRecoverySchema), asyncHandler(rotateRecoveryCode));
router.delete('/account', requireAuth, validateBody(deleteAccountSchema), asyncHandler(deleteAccount));

export default router;
