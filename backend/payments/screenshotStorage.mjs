import crypto from 'node:crypto';

export const MAX_SCREENSHOT_BYTES = 5 * 1024 * 1024; // 5 MB

const MIME_TO_EXT = Object.freeze({
  'image/jpeg': 'jpg',
  'image/png': 'png',
  'image/webp': 'webp'
});

/**
 * Verifies actual file magic bytes so spoofed Content-Type headers are rejected.
 */
export function detectImageMimeType(buffer) {
  if (!Buffer.isBuffer(buffer) || buffer.length < 12) return null;

  // JPEG: FF D8 FF
  if (buffer[0] === 0xff && buffer[1] === 0xd8 && buffer[2] === 0xff) {
    return 'image/jpeg';
  }
  // PNG: 89 50 4E 47 0D 0A 1A 0A
  if (
    buffer[0] === 0x89 &&
    buffer[1] === 0x50 &&
    buffer[2] === 0x4e &&
    buffer[3] === 0x47 &&
    buffer[4] === 0x0d &&
    buffer[5] === 0x0a &&
    buffer[6] === 0x1a &&
    buffer[7] === 0x0a
  ) {
    return 'image/png';
  }
  // WEBP: RIFF....WEBP
  if (
    buffer.subarray(0, 4).toString('ascii') === 'RIFF' &&
    buffer.subarray(8, 12).toString('ascii') === 'WEBP'
  ) {
    return 'image/webp';
  }
  return null;
}

export function validateScreenshotUpload({ buffer, declaredMimeType }) {
  if (!Buffer.isBuffer(buffer) || buffer.length === 0) {
    throw new Error('EMPTY_SCREENSHOT_FILE');
  }
  if (buffer.length > MAX_SCREENSHOT_BYTES) {
    throw new Error('SCREENSHOT_TOO_LARGE');
  }
  const detectedMime = detectImageMimeType(buffer);
  if (!detectedMime || !MIME_TO_EXT[detectedMime]) {
    throw new Error('UNSUPPORTED_SCREENSHOT_TYPE');
  }
  if (declaredMimeType && declaredMimeType.toLowerCase() !== detectedMime) {
    // Allow image/jpg alias for image/jpeg
    const normalizedDeclared = declaredMimeType.toLowerCase() === 'image/jpg'
      ? 'image/jpeg'
      : declaredMimeType.toLowerCase();
    if (normalizedDeclared !== detectedMime) {
      throw new Error('MIME_TYPE_MISMATCH');
    }
  }
  return { mimeType: detectedMime, extension: MIME_TO_EXT[detectedMime] };
}

export function buildSafeScreenshotPath({ captainUid, paymentRequestId, extension }) {
  if (!/^[a-zA-Z0-9_-]{3,128}$/.test(captainUid)) throw new Error('INVALID_CAPTAIN_UID');
  if (!/^[a-zA-Z0-9_-]{3,64}$/.test(paymentRequestId)) throw new Error('INVALID_PAYMENT_REQUEST_ID');
  if (!['jpg', 'png', 'webp'].includes(extension)) throw new Error('UNSUPPORTED_SCREENSHOT_TYPE');

  const randomName = crypto.randomUUID();
  return `payment_proofs/${captainUid}/${paymentRequestId}/${randomName}.${extension}`;
}

export function assertScreenshotAccess({ requesterUid, isOwner, paymentRequest }) {
  if (!requesterUid) throw new Error('UNAUTHORIZED');
  if (!paymentRequest || !paymentRequest.screenshotStoragePath) {
    throw new Error('SCREENSHOT_NOT_FOUND');
  }
  if (paymentRequest.screenshotStoragePath.includes('..')) {
    throw new Error('INVALID_SCREENSHOT_PATH');
  }
  if (!isOwner && paymentRequest.captainUid !== requesterUid) {
    throw new Error('FORBIDDEN_SCREENSHOT_ACCESS');
  }
  return paymentRequest.screenshotStoragePath;
}
