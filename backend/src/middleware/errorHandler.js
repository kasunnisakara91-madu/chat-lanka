import { fail } from '../utils/response.js';

export function notFoundHandler(_req, res) {
  return fail(res, 'API endpoint not found.', 404);
}

export function errorHandler(err, _req, res, _next) {
  if (err?.name === 'MulterError') {
    if (err.code === 'LIMIT_FILE_SIZE') {
      return fail(res, 'File exceeds maximum allowed size of 25 MB.', 413);
    }
    return fail(res, err.message || 'File upload failed.', 400);
  }

  if (err?.message?.startsWith('Unsupported file type')) {
    return fail(res, err.message, 415);
  }

  if (err?.code === 11000) {
    const field = Object.keys(err.keyPattern || {})[0] || 'field';
    return fail(res, `An account or record with that ${field} already exists.`, 409);
  }

  if (err?.name === 'CastError') {
    return fail(res, 'Invalid resource identifier.', 400);
  }

  const status = err?.statusCode || 500;
  const message = status >= 500 ? 'Internal server error.' : (err?.message || 'Request failed.');
  if (status >= 500) {
    console.error('[CHAT LANKA Error]', err?.message || err);
  }
  return fail(res, message, status);
}
