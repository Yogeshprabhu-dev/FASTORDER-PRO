import test from 'node:test';
import assert from 'node:assert/strict';
import { OwnerService } from '../owner-security/ownerService.mjs';

function createInMemoryOwnerStore() {
  const owners = new Map();
  const captains = new Map([
    ['cap-1', { uid: 'cap-1', email: 'ravi@example.com', displayName: 'Ravi', phone: '9876543210', accountStatus: 'ACTIVE', membershipStatus: 'NONE', createdAtMillis: 1_700_000_000_000 }],
    ['cap-2', { uid: 'cap-2', email: 'anil@example.com', displayName: 'Anil', phone: '9123456789', accountStatus: 'BLOCKED', membershipStatus: 'EXPIRED', createdAtMillis: 1_699_000_000_000 }]
  ]);
  const subscriptions = new Map();
  const payments = new Map([
    ['ord_1', { orderId: 'ord_1', paymentId: 'pay_1', captainId: 'cap-1', planId: 'monthly', amountInr: 299, status: 'CAPTURED_VERIFIED', complimentary: false, createdAtMillis: 1_700_000_000_000 }]
  ]);
  const plans = new Map();
  const tickets = new Map();
  const messages = [];
  const auditLogs = [];
  let platformSettings = {};

  const store = {
    async getOwnerAccount(uid) { return owners.get(uid) ?? null; },
    async listOwnerAccounts() { return [...owners.values()]; },
    async saveOwnerAccount(uid, data) { owners.set(uid, data); },
    async listCaptains() { return [...captains.values()]; },
    async getCaptain(uid) { return captains.get(uid) ?? null; },
    async updateCaptain(uid, patch) { captains.set(uid, { ...captains.get(uid), ...patch }); },
    async saveSubscription(id, data) { subscriptions.set(id, data); },
    async listPayments() { return [...payments.values()]; },
    async getPlan(id) { return plans.get(id) ?? null; },
    async savePlan(id, data) { plans.set(id, data); },
    async listSupportTickets() { return [...tickets.values()]; },
    async getSupportTicket(id) { return tickets.get(id) ?? null; },
    async updateSupportTicket(id, patch) { tickets.set(id, { ...tickets.get(id), ...patch }); },
    async addSupportMessage(msg) { messages.push(msg); },
    async getPlatformSettings() { return platformSettings; },
    async savePlatformSettings(data) { platformSettings = data; },
    async saveAnnouncement() {},
    async appendAuditLog(entry) { auditLogs.push(entry); },
    async listAuditLogs(limit) { return auditLogs.slice(0, limit); }
  };

  return { store, captains, subscriptions, payments, auditLogs };
}

test('allows only one owner account and rejects captains or stale reauth', async () => {
  const now = 1_700_000_100_000;
  const { store } = createInMemoryOwnerStore();
  const svc = new OwnerService(store, () => now);

  await svc.provisionSingleOwner({ uid: 'owner-1', email: 'owner@fastorderpro.in', allowedDeviceIds: ['dev-1'] });

  // Second owner provisioning must fail
  await assert.rejects(
    () => svc.provisionSingleOwner({ uid: 'owner-2', email: 'staff@fastorderpro.in' }),
    /OWNER_ALREADY_EXISTS/
  );

  // Captain cannot authorize as owner
  await assert.rejects(
    () => svc.verifyOwnerIdentity({ uid: 'cap-1', deviceId: 'dev-1' }),
    /OWNER_ACCESS_DENIED/
  );

  // Wrong device blocked
  await assert.rejects(
    () => svc.verifyOwnerIdentity({ uid: 'owner-1', deviceId: 'dev-unknown' }),
    /OWNER_DEVICE_NOT_ALLOWED/
  );

  // Stale auth_time blocked for sensitive ops
  await assert.rejects(
    () => svc.verifyOwnerIdentity({
      uid: 'owner-1',
      deviceId: 'dev-1',
      authTimeSeconds: Math.floor(now / 1000) - 3600,
      requireFreshAuth: true
    }),
    /OWNER_REAUTH_REQUIRED/
  );

  const ok = await svc.verifyOwnerIdentity({
    uid: 'owner-1',
    deviceId: 'dev-1',
    authTimeSeconds: Math.floor(now / 1000) - 60,
    requireFreshAuth: true
  });
  assert.equal(ok.uid, 'owner-1');
});

test('owner captain search, block/unblock, complimentary membership, and audit logs', async () => {
  const now = 1_700_000_100_000;
  const { store, captains, payments, subscriptions, auditLogs } = createInMemoryOwnerStore();
  const svc = new OwnerService(store, () => now);

  const search = await svc.searchCaptains('ravi');
  assert.equal(search.length, 1);
  assert.equal(search[0].uid, 'cap-1');

  await svc.setCaptainAccountStatus({
    ownerUid: 'owner-1',
    captainId: 'cap-1',
    accountStatus: 'BLOCKED',
    reason: 'Policy review'
  });
  assert.equal(captains.get('cap-1').accountStatus, 'BLOCKED');

  await svc.setCaptainAccountStatus({
    ownerUid: 'owner-1',
    captainId: 'cap-1',
    accountStatus: 'ACTIVE',
    reason: 'Cleared'
  });
  assert.equal(captains.get('cap-1').accountStatus, 'ACTIVE');

  // Complimentary grant must not create fake paid payment
  const initialPaymentCount = payments.size;
  await svc.manageCaptainMembership({
    ownerUid: 'owner-1',
    captainId: 'cap-1',
    operation: 'GRANT_COMPLIMENTARY',
    durationHours: 72,
    reason: 'Goodwill'
  });
  assert.equal(captains.get('cap-1').complimentary, true);
  assert.equal(payments.size, initialPaymentCount);
  assert.equal(subscriptions.size, 1);

  const foundPayments = await svc.searchPayments({ query: 'pay_1', status: 'CAPTURED_VERIFIED' });
  assert.equal(foundPayments.length, 1);

  assert.equal(auditLogs.length, 3);
  assert.equal(auditLogs[0].action, 'CAPTAIN_BLOCKED');
  assert.equal(auditLogs[1].action, 'CAPTAIN_UNBLOCKED');
  assert.equal(auditLogs[2].action, 'MEMBERSHIP_GRANT_COMPLIMENTARY');
});
