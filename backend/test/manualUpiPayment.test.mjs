import test from 'node:test';
import assert from 'node:assert/strict';
import fs from 'node:fs';
import path from 'node:path';
import express from 'express';
import { PaymentService } from '../payments/paymentService.mjs';
import { createListPaymentRequestsHandler } from '../payments/paymentRouteHandlers.mjs';
import { RazorpayProvider } from '../payments/providers/RazorpayProvider.mjs';
import { getPaymentConfig } from '../config/paymentConfig.mjs';
import {
  assertScreenshotAccess,
  buildSafeScreenshotPath,
  MAX_SCREENSHOT_BYTES,
  validateScreenshotUpload
} from '../payments/screenshotStorage.mjs';

function createInMemoryStore() {
  const users = new Map([
    ['cap-1', { uid: 'cap-1', membershipStatus: 'NONE', membershipExpiryMillis: 0 }],
    ['cap-2', { uid: 'cap-2', membershipStatus: 'NONE', membershipExpiryMillis: 0 }],
    ['owner-1', { uid: 'owner-1', role: 'owner' }]
  ]);
  const paymentRequests = new Map();
  const usedUtrs = new Map();
  const payments = new Map();
  const subscriptions = new Map();
  const auditLogs = [];
  let txQueue = Promise.resolve();

  return {
    users,
    paymentRequests,
    usedUtrs,
    payments,
    subscriptions,
    auditLogs,
    async savePaymentRequest(id, data) {
      paymentRequests.set(id, { ...data });
    },
    async listPaymentRequestsByCaptain(uid) {
      return [...paymentRequests.values()].filter((r) => r.captainUid === uid);
    },
    async listPaymentRequestsForOwner({ status = '' } = {}) {
      return [...paymentRequests.values()].filter((r) => !status || r.status === status);
    },
    async runTransaction(fn) {
      const run = txQueue.then(async () => {
        const tx = {
          async getPaymentRequest(id) {
            return paymentRequests.get(id) ? { ...paymentRequests.get(id) } : null;
          },
          async updatePaymentRequest(id, patch) {
            paymentRequests.set(id, { ...paymentRequests.get(id), ...patch });
          },
          async getUsedUtr(utr) {
            return usedUtrs.get(utr) ? { ...usedUtrs.get(utr) } : null;
          },
          async saveUsedUtr(utr, data) {
            usedUtrs.set(utr, { ...data });
          },
          async deleteUsedUtr(utr) {
            usedUtrs.delete(utr);
          },
          async getUser(uid) {
            return users.get(uid) ? { ...users.get(uid) } : null;
          },
          async updateUserMembership(uid, patch) {
            users.set(uid, { ...users.get(uid), ...patch });
          },
          async saveSubscription(id, data) {
            subscriptions.set(id, { ...data });
          },
          async savePayment(id, data) {
            payments.set(id, { ...data });
          },
          async saveAuditLog(entry) {
            auditLogs.push(entry);
          }
        };
        return fn(tx);
      });
      txQueue = run.catch(() => {});
      return run;
    }
  };
}

test('payment config defaults to MANUAL_UPI with Razorpay disabled and exact plan pricing', () => {
  const cfg = getPaymentConfig({});
  assert.equal(cfg.activePaymentProvider, 'MANUAL_UPI');
  assert.equal(cfg.razorpayEnabled, false);
  assert.deepEqual(
    cfg.plans.map((p) => [p.id, p.priceInr, p.durationHours]),
    [
      ['daily', 19, 24],
      ['weekly', 99, 168],
      ['monthly', 299, 720]
    ]
  );
});

test('future provider selection safeguards reject client override and disabled RazorpayProvider', async () => {
  const store = createInMemoryStore();
  const service = new PaymentService({
    store,
    configProvider: () => getPaymentConfig({})
  });

  await assert.rejects(
    () => service.createPaymentRequest({
      captainUid: 'cap-1',
      planId: 'daily',
      clientRequestedProvider: 'RAZORPAY'
    }),
    /PAYMENT_PROVIDER_MISMATCH/
  );

  const rzp = new RazorpayProvider({ enabled: false });
  await assert.rejects(() => rzp.createPaymentRequest(), /RAZORPAY_DISABLED/);
});

test('manual UPI request creation, UTR validation, duplicate submission, and duplicate UTR prevention', async () => {
  const store = createInMemoryStore();
  let now = 1_700_000_000_000;
  const service = new PaymentService({
    store,
    configProvider: () => getPaymentConfig({ FASTORDER_UPI_ID: 'fastorder@icici' }),
    clock: () => now
  });

  const req1 = await service.createPaymentRequest({ captainUid: 'cap-1', planId: 'monthly' });
  assert.equal(req1.status, 'AWAITING_PAYMENT');
  assert.equal(req1.amountPaise, 29900);
  assert.equal(req1.paymentProvider, 'MANUAL_UPI');

  // Invalid UTR rejected
  await assert.rejects(
    () => service.submitPaymentDetails({
      captainUid: 'cap-1',
      paymentRequestId: req1.paymentRequestId,
      utrReference: 'bad!'
    }),
    /INVALID_UTR_REFERENCE/
  );

  // Valid submission transitions to SUBMITTED
  const submitted = await service.submitPaymentDetails({
    captainUid: 'cap-1',
    paymentRequestId: req1.paymentRequestId,
    utrReference: 'utr1234567890'
  });
  assert.equal(submitted.status, 'SUBMITTED');
  assert.equal(submitted.utrReference, 'UTR1234567890');

  // Duplicate submission on same request rejected
  await assert.rejects(
    () => service.submitPaymentDetails({
      captainUid: 'cap-1',
      paymentRequestId: req1.paymentRequestId,
      utrReference: 'UTR9999999999'
    }),
    /DUPLICATE_OR_INVALID_SUBMISSION/
  );

  // Duplicate UTR across another captain/request rejected
  const req2 = await service.createPaymentRequest({ captainUid: 'cap-2', planId: 'daily' });
  await assert.rejects(
    () => service.submitPaymentDetails({
      captainUid: 'cap-2',
      paymentRequestId: req2.paymentRequestId,
      utrReference: 'UTR1234567890'
    }),
    /DUPLICATE_UTR_REFERENCE/
  );
});

test('admin approval activates membership with server expiry, prevents self-approval and concurrent double approval', async () => {
  const store = createInMemoryStore();
  const now = 1_700_000_000_000;
  const service = new PaymentService({
    store,
    configProvider: () => getPaymentConfig({}),
    clock: () => now
  });

  const created = await service.createPaymentRequest({ captainUid: 'cap-1', planId: 'weekly' });
  await service.submitPaymentDetails({
    captainUid: 'cap-1',
    paymentRequestId: created.paymentRequestId,
    utrReference: '412345678901'
  });

  // Unauthorized / self-approval prevented
  await assert.rejects(
    () => service.approvePaymentRequest({ ownerUid: '', paymentRequestId: created.paymentRequestId }),
    /UNAUTHORIZED/
  );
  await assert.rejects(
    () => service.approvePaymentRequest({ ownerUid: 'cap-1', paymentRequestId: created.paymentRequestId }),
    /SELF_APPROVAL_FORBIDDEN/
  );

  // Concurrent approval requests: only one succeeds, second fails with ALREADY_APPROVED
  const results = await Promise.allSettled([
    service.approvePaymentRequest({ ownerUid: 'owner-1', paymentRequestId: created.paymentRequestId }),
    service.approvePaymentRequest({ ownerUid: 'owner-1', paymentRequestId: created.paymentRequestId })
  ]);
  const fulfilled = results.filter((r) => r.status === 'fulfilled');
  const rejected = results.filter((r) => r.status === 'rejected');
  assert.equal(fulfilled.length, 1);
  assert.equal(rejected.length, 1);
  assert.match(rejected[0].reason.message, /ALREADY_APPROVED/);

  const cap = store.users.get('cap-1');
  assert.equal(cap.membershipStatus, 'ACTIVE');
  assert.equal(cap.activePlanId, 'weekly');
  assert.equal(cap.membershipExpiryMillis, now + 168 * 60 * 60 * 1000);
  assert.equal(store.auditLogs.length, 1);
  assert.equal(store.auditLogs[0].action, 'PAYMENT_REQUEST_APPROVED');
});

test('admin rejection requires reason, keeps membership inactive, and prevents unauthorized rejection', async () => {
  const store = createInMemoryStore();
  const service = new PaymentService({
    store,
    configProvider: () => getPaymentConfig({})
  });

  const created = await service.createPaymentRequest({ captainUid: 'cap-1', planId: 'daily' });
  await service.submitPaymentDetails({
    captainUid: 'cap-1',
    paymentRequestId: created.paymentRequestId,
    utrReference: '512345678901'
  });

  await assert.rejects(
    () => service.rejectPaymentRequest({ ownerUid: '', paymentRequestId: created.paymentRequestId, reason: 'No credit' }),
    /UNAUTHORIZED/
  );
  await assert.rejects(
    () => service.rejectPaymentRequest({ ownerUid: 'owner-1', paymentRequestId: created.paymentRequestId, reason: '   ' }),
    /REJECTION_REASON_REQUIRED/
  );

  const rejected = await service.rejectPaymentRequest({
    ownerUid: 'owner-1',
    paymentRequestId: created.paymentRequestId,
    reason: 'UTR not found in bank statement'
  });
  assert.equal(rejected.status, 'REJECTED');
  assert.equal(store.users.get('cap-1').membershipStatus, 'NONE');
  assert.equal(store.auditLogs.at(-1).action, 'PAYMENT_REQUEST_REJECTED');
});

test('screenshot validation and access authorization enforce file type, size, path safety, and ownership', () => {
  const validPng = Buffer.from([0x89, 0x50, 0x4e, 0x47, 0x0d, 0x0a, 0x1a, 0x0a, 0x00, 0x00, 0x00, 0x0d]);
  const validated = validateScreenshotUpload({ buffer: validPng, declaredMimeType: 'image/png' });
  assert.equal(validated.extension, 'png');

  assert.throws(
    () => validateScreenshotUpload({ buffer: Buffer.from('not-an-image-payload'), declaredMimeType: 'image/png' }),
    /UNSUPPORTED_SCREENSHOT_TYPE/
  );
  assert.throws(
    () => validateScreenshotUpload({ buffer: Buffer.alloc(MAX_SCREENSHOT_BYTES + 1, 0xff), declaredMimeType: 'image/jpeg' }),
    /SCREENSHOT_TOO_LARGE/
  );

  const safePath = buildSafeScreenshotPath({ captainUid: 'cap-1', paymentRequestId: 'pr_123', extension: 'png' });
  assert.ok(safePath.startsWith('payment_proofs/cap-1/pr_123/'));

  const reqRecord = { captainUid: 'cap-1', screenshotStoragePath: safePath };
  assert.equal(assertScreenshotAccess({ requesterUid: 'cap-1', isOwner: false, paymentRequest: reqRecord }), safePath);
  assert.equal(assertScreenshotAccess({ requesterUid: 'owner-1', isOwner: true, paymentRequest: reqRecord }), safePath);
  assert.throws(
    () => assertScreenshotAccess({ requesterUid: 'cap-2', isOwner: false, paymentRequest: reqRecord }),
    /FORBIDDEN_SCREENSHOT_ACCESS/
  );
  assert.throws(
    () => assertScreenshotAccess({
      requesterUid: 'owner-1',
      isOwner: true,
      paymentRequest: { captainUid: 'cap-1', screenshotStoragePath: '../secret.json' }
    }),
    /INVALID_SCREENSHOT_PATH/
  );
});

test('firestore.rules locks payment_requests and used_utrs from client writes', () => {
  const rulesPath = path.resolve(process.cwd(), '..', 'firebase', 'firestore.rules');
  const rules = fs.readFileSync(rulesPath, 'utf8');
  assert.match(rules, /match \/payment_requests\/\{requestId\}/);
  assert.match(rules, /resource\.data\.captainUid == request\.auth\.uid/);
  assert.match(rules, /match \/used_utrs\/\{utr\}/);
});

test('GET /api/payments/requests returns sanitized 500 JSON when Firestore query fails without crashing Express 4', async () => {
  const loggedErrors = [];
  const failingPaymentService = {
    async listCaptainPaymentRequests() {
      throw new Error('FAILED_PRECONDITION: The query requires an index');
    }
  };
  const app = express();
  app.use((req, _res, next) => {
    req.user = { uid: 'cap-1' };
    next();
  });
  app.get(
    '/api/payments/requests',
    createListPaymentRequestsHandler({
      paymentService: failingPaymentService,
      logger: { error: (...args) => loggedErrors.push(args.join(' ')) }
    })
  );

  const server = await new Promise((resolve) => {
    const s = app.listen(0, '127.0.0.1', () => resolve(s));
  });
  try {
    const { port } = server.address();
    const res = await fetch(`http://127.0.0.1:${port}/api/payments/requests`);
    assert.equal(res.status, 500);
    const body = await res.json();
    assert.deepEqual(body, { error: 'PAYMENT_REQUESTS_FETCH_FAILED' });
    assert.equal(loggedErrors.length, 1);
    assert.match(loggedErrors[0], /FAILED_PRECONDITION/);
  } finally {
    await new Promise((resolve) => server.close(resolve));
  }
});
