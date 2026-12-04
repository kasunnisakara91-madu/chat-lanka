import { verifyAccessToken } from '../utils/jwt.js';
import { fail } from '../utils/response.js';
import { User } from '../models/index.js';

export async function requireAuth(req, res, next) {
  try {
    const header = req.headers.authorization || '';
    if (!header.startsWith('Bearer ')) {
      return fail(res, 'Authentication token required.', 401);
    }

    const token = header.slice(7).trim();
    if (!token) {
      return fail(res, 'Authentication token required.', 401);
    }

    const decoded = verifyAccessToken(token);
    const user = await User.findById(decoded.sub);
    if (!user) {
      return fail(res, 'Account no longer exists.', 401);
    }

    req.user = user;
    req.userId = user._id.toString();
    return next();
  } catch (err) {
    return fail(res, 'Invalid or expired access token.', 401);
  }
}
