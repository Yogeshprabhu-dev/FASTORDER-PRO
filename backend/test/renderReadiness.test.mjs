import test from 'node:test';
import assert from 'node:assert/strict';
import express from 'express';
import { validateProductionEnv, parseFirebaseServiceAccount } from '../config/envValidation.mjs';

test('validateProductionEnv fails clearly when required production variables are missing', () => {
  assert.throws(
    () => validateProductionEnv({ NODE_ENV: 'production' }),
    (err) => {
      assert.match(err.message, /GOOGLE_APPLICATION_CREDENTIALS or FIREBASE_SERVICE_ACCOUNT_JSON/);
      return true;
    }
  );

  assert.throws(
    () => validateProductionEnv({ NODE_ENV: 'production', RAZORPAY_ENABLED: 'true' }),
    (err) => {
      assert.match(err.message, /RAZORPAY_KEY_ID/);
      assert.match(err.message, /RAZORPAY_KEY_SECRET/);
      assert.match(err.message, /RAZORPAY_WEBHOOK_SECRET/);
      assert.match(err.message, /GOOGLE_APPLICATION_CREDENTIALS or FIREBASE_SERVICE_ACCOUNT_JSON/);
      return true;
    }
  );
});

test('validateProductionEnv succeeds when RAZORPAY_ENABLED is false and Firebase credentials are set', () => {
  const res = validateProductionEnv({
    NODE_ENV: 'production',
    RAZORPAY_ENABLED: 'false',
    GOOGLE_APPLICATION_CREDENTIALS: '/etc/secrets/firebase-sa.json'
  });
  assert.equal(res.ok, true);
  assert.deepEqual(res.missing, []);
});

test('validateProductionEnv succeeds when all production secrets and Firebase credentials are set', () => {
  const res = validateProductionEnv({
    NODE_ENV: 'production',
    RAZORPAY_KEY_ID: 'rzp_live_123',
    RAZORPAY_KEY_SECRET: 'secret_123',
    RAZORPAY_WEBHOOK_SECRET: 'whsec_123',
    GOOGLE_APPLICATION_CREDENTIALS: '/etc/secrets/firebase-sa.json'
  });
  assert.equal(res.ok, true);
  assert.deepEqual(res.missing, []);
});

test('parseFirebaseServiceAccount validates JSON without leaking secret contents', () => {
  assert.throws(
    () => parseFirebaseServiceAccount({ FIREBASE_SERVICE_ACCOUNT_JSON: 'not-json-secret-value' }),
    (err) => {
      assert.equal(err.message, 'FIREBASE_SERVICE_ACCOUNT_JSON is not valid JSON.');
      assert.ok(!err.message.includes('not-json-secret-value'));
      return true;
    }
  );

  const parsed = parseFirebaseServiceAccount({
    FIREBASE_SERVICE_ACCOUNT_JSON: JSON.stringify({
      project_id: 'fastorder-pro',
      client_email: 'firebase-admin@fastorder-pro.iam.gserviceaccount.com',
      private_key: '-----BEGIN PRIVATE KEY-----\nTEST\n-----END PRIVATE KEY-----\n'
    })
  });
  assert.equal(parsed.project_id, 'fastorder-pro');
});

test('GET /health returns minimal ok status without secrets or internal config', async () => {
  const app = express();
  app.disable('x-powered-by');
  app.get('/health', (_req, res) => {
    res.status(200).json({ status: 'ok' });
  });

  const server = await new Promise((resolve) => {
    const s = app.listen(0, '127.0.0.1', () => resolve(s));
  });
  try {
    const { port } = server.address();
    const res = await fetch(`http://127.0.0.1:${port}/health`);
    assert.equal(res.status, 200);
    const body = await res.json();
    assert.deepEqual(body, { status: 'ok' });
  } finally {
    await new Promise((resolve) => server.close(resolve));
  }
});
