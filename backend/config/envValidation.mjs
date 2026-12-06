/**
 * Validates required production environment variables without exposing secret values.
 */
export function validateProductionEnv(env = process.env) {
  const isProduction = env.NODE_ENV === 'production' || env.RENDER === 'true';
  if (!isProduction) {
    return { ok: true, missing: [] };
  }

  const missing = [];
  const razorpayEnabled = env.RAZORPAY_ENABLED?.trim().toLowerCase() === 'true';
  if (razorpayEnabled) {
    if (!env.RAZORPAY_KEY_ID?.trim()) missing.push('RAZORPAY_KEY_ID');
    if (!env.RAZORPAY_KEY_SECRET?.trim()) missing.push('RAZORPAY_KEY_SECRET');
    if (!env.RAZORPAY_WEBHOOK_SECRET?.trim()) missing.push('RAZORPAY_WEBHOOK_SECRET');
  }

  const hasFirebaseCredentials = Boolean(
    env.GOOGLE_APPLICATION_CREDENTIALS?.trim() ||
    env.FIREBASE_SERVICE_ACCOUNT_JSON?.trim() ||
    env.FIREBASE_CONFIG?.trim()
  );
  if (!hasFirebaseCredentials) {
    missing.push('GOOGLE_APPLICATION_CREDENTIALS or FIREBASE_SERVICE_ACCOUNT_JSON');
  }

  if (missing.length > 0) {
    throw new Error(
      `Missing required production environment configuration: ${missing.join(', ')}`
    );
  }

  return { ok: true, missing: [] };
}

/**
 * Parses FIREBASE_SERVICE_ACCOUNT_JSON if provided, otherwise returns null so
 * Firebase Admin uses GOOGLE_APPLICATION_CREDENTIALS / Application Default Credentials.
 */
export function parseFirebaseServiceAccount(env = process.env) {
  const rawJson = env.FIREBASE_SERVICE_ACCOUNT_JSON?.trim();
  if (!rawJson) return null;

  try {
    const parsed = JSON.parse(rawJson);
    if (!parsed || typeof parsed !== 'object' || !parsed.project_id || !parsed.client_email || !parsed.private_key) {
      throw new Error('FIREBASE_SERVICE_ACCOUNT_JSON is missing required service account fields.');
    }
    return parsed;
  } catch (err) {
    if (err.message.includes('FIREBASE_SERVICE_ACCOUNT_JSON')) {
      throw err;
    }
    throw new Error('FIREBASE_SERVICE_ACCOUNT_JSON is not valid JSON.');
  }
}
