import test from 'node:test';
import assert from 'node:assert/strict';
import crypto from 'node:crypto';
import { verifyPaymentSignature } from '../payments/razorpayCrypto.mjs';
import { MembershipService } from '../payments/membershipService.mjs';
import { handleRazorpayWebhook } from '../webhooks/webhookHandler.mjs';

function createInMemoryStore() {
  const payments = new Map();
  const users = new Map([['cap-1', { uid: 'cap-1', membershipExpiryMillis: 0 }]]);
  const subscriptions = new Map();
  const processedEvents = new Set();

  const store = {
    async savePayment(id, data) { payments.set(id, { ...data }); },
    async runTransaction(fn) {
      const tx = {
        async getPayment(id) { return payments.get(id) ?? null; },
        async updatePayment(id, patch) { payments.set(id, { ...payments.get(id), ...patch }); },
        async getUser(uid) { return users.get(uid) ?? null; },
        async updateUserMembership(uid, patch) { users.set(uid, { ...users.get(uid), ...patch }); },
        async getSubscriptionByOrderId(orderId) { return subscriptions.get(`sub_${orderId}`) ?? null; },
        async saveSubscription(id, data) { subscriptions.set(id, { ...data }); }
      };
      return fn(tx);
    }
  };
  const webhookStore = {
    async hasProcessedEvent(id) { return processedEvents.has(id); },
    async markEventProcessed(id) { processedEvents.add(id); }
  };
  return { store, webhookStore, payments, users, subscriptions };
}

test('verifies valid and rejects invalid Razorpay payment signatures', () => {
  const secret = 'test_secret_123';
  const sig = crypto.createHmac('sha256', secret).update('order_1|pay_1').digest('hex');

  assert.equal(verifyPaymentSignature({ orderId: 'order_1', paymentId: 'pay_1', signature: sig, keySecret: secret }), true);
  assert.equal(verifyPaymentSignature({ orderId: 'order_1', paymentId: 'pay_1', signature: 'tampered', keySecret: secret }), false);
});

test('prevents duplicate membership activation and extends cleanly on renewal', async () => {
  let now = 1_700_000_000_000;
  const { store, users } = createInMemoryStore();
  const svc = new MembershipService(store, () => now);

  await svc.recordOrderCreated({ captainId: 'cap-1', orderId: 'ord_1', planId: 'daily' });
  const first = await svc.activateFromVerifiedPayment({
    captainId: 'cap-1', orderId: 'ord_1', paymentId: 'pay_1', planId: 'daily'
  });
  assert.equal(first.alreadyProcessed, false);
  const expectedFirstExpiry = now + 24 * 60 * 60 * 1000;
  assert.equal(users.get('cap-1').membershipExpiryMillis, expectedFirstExpiry);

  // Duplicate activation attempt must NOT extend again
  const dup = await svc.activateFromVerifiedPayment({
    captainId: 'cap-1', orderId: 'ord_1', paymentId: 'pay_1', planId: 'daily'
  });
  assert.equal(dup.alreadyProcessed, true);
  assert.equal(users.get('cap-1').membershipExpiryMillis, expectedFirstExpiry);

  // Renewal before expiry extends from currentExpiry
  await svc.recordOrderCreated({ captainId: 'cap-1', orderId: 'ord_2', planId: 'weekly' });
  await svc.activateFromVerifiedPayment({
    captainId: 'cap-1', orderId: 'ord_2', paymentId: 'pay_2', planId: 'weekly'
  });
  assert.equal(
    users.get('cap-1').membershipExpiryMillis,
    expectedFirstExpiry + 7 * 24 * 60 * 60 * 1000
  );
});

test('webhook rejects invalid signature and deduplicates repeated webhook events', async () => {
  const { store, webhookStore, users } = createInMemoryStore();
  const svc = new MembershipService(store, () => 1_700_000_000_000);
  await svc.recordOrderCreated({ captainId: 'cap-1', orderId: 'ord_w1', planId: 'monthly' });

  const payload = {
    event: 'payment.captured',
    payload: { payment: { entity: { id: 'pay_w1', order_id: 'ord_w1', notes: { captainId: 'cap-1', planId: 'monthly' } } } }
  };
  const rawBody = JSON.stringify(payload);
  const webhookSecret = 'wh_secret_abc';
  const sig = crypto.createHmac('sha256', webhookSecret).update(rawBody).digest('hex');

  const bad = await handleRazorpayWebhook({
    rawBody, signature: 'bad', webhookSecret, eventId: 'evt_1', payload, membershipService: svc, webhookStore
  });
  assert.equal(bad.status, 401);

  const ok1 = await handleRazorpayWebhook({
    rawBody, signature: sig, webhookSecret, eventId: 'evt_1', payload, membershipService: svc, webhookStore
  });
  assert.equal(ok1.status, 200);
  assert.equal(users.get('cap-1').activePlanId, 'monthly');

  const ok2 = await handleRazorpayWebhook({
    rawBody, signature: sig, webhookSecret, eventId: 'evt_1', payload, membershipService: svc, webhookStore
  });
  assert.equal(ok2.body.status, 'DUPLICATE_EVENT_IGNORED');
});

test('complimentary membership is marked complimentary without fake payment record', async () => {
  const { store, payments, users, subscriptions } = createInMemoryStore();
  const svc = new MembershipService(store, () => 1_700_000_000_000);
  const sub = await svc.grantComplimentaryMembership({
    ownerId: 'owner-1', captainId: 'cap-1', durationHours: 48, reason: 'Support goodwill'
  });

  assert.equal(sub.complimentary, true);
  assert.equal(users.get('cap-1').complimentary, true);
  assert.equal(payments.size, 0);
  assert.equal(subscriptions.size, 1);
});
