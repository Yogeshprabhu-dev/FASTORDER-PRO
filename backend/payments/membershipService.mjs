import { validatePlan } from './plans.mjs';

/**
 * Idempotent server-side membership activation & payment state transitions.
 * Works against Firestore Admin SDK or an injected in-memory store for unit tests.
 */
export class MembershipService {
  constructor(store, clock = () => Date.now()) {
    this.store = store;
    this.clock = clock;
  }

  async recordOrderCreated({ captainId, orderId, planId }) {
    const plan = validatePlan(planId);
    if (!plan) throw new Error('INVALID_PLAN');

    const now = this.clock();
    await this.store.savePayment(orderId, {
      orderId,
      paymentId: null,
      captainId,
      planId: plan.id,
      planName: plan.name,
      amountPaise: plan.amountPaise,
      amountInr: plan.priceInr,
      currency: plan.currency,
      status: 'CREATED',
      complimentary: false,
      createdAtMillis: now,
      updatedAtMillis: now
    });
    return plan;
  }

  async activateFromVerifiedPayment({ captainId, orderId, paymentId, planId }) {
    const plan = validatePlan(planId);
    if (!plan) throw new Error('INVALID_PLAN');

    return this.store.runTransaction(async (tx) => {
      const existingPayment = await tx.getPayment(orderId);
      if (!existingPayment) throw new Error('ORDER_NOT_FOUND');
      if (existingPayment.captainId !== captainId) throw new Error('FORBIDDEN_CAPTAIN_MISMATCH');
      if (existingPayment.amountPaise !== plan.amountPaise) throw new Error('AMOUNT_MISMATCH');

      // Idempotency guard: prevent duplicate activation for the same order/payment
      if (existingPayment.status === 'CAPTURED_VERIFIED') {
        const existingSub = await tx.getSubscriptionByOrderId(orderId);
        return { alreadyProcessed: true, subscription: existingSub };
      }

      const serverNow = this.clock();
      const user = await tx.getUser(captainId);
      const currentExpiry = user?.membershipExpiryMillis ?? 0;
      const baseTime = Math.max(currentExpiry, serverNow);
      const newExpiry = baseTime + plan.durationHours * 60 * 60 * 1000;

      const subscriptionId = `sub_${orderId}`;
      const subscription = {
        id: subscriptionId,
        captainId,
        orderId,
        paymentId,
        planId: plan.id,
        planSnapshot: {
          name: plan.name,
          priceInr: plan.priceInr,
          durationHours: plan.durationHours
        },
        complimentary: false,
        activatedAtMillis: serverNow,
        expiresAtMillis: newExpiry,
        status: 'ACTIVE'
      };

      await tx.updatePayment(orderId, {
        paymentId,
        status: 'CAPTURED_VERIFIED',
        updatedAtMillis: serverNow
      });
      await tx.saveSubscription(subscriptionId, subscription);
      await tx.updateUserMembership(captainId, {
        membershipStatus: 'ACTIVE',
        activePlanId: plan.id,
        membershipActivatedAtMillis: serverNow,
        membershipExpiryMillis: newExpiry,
        complimentary: false
      });

      return { alreadyProcessed: false, subscription };
    });
  }

  async recordPaymentFailure({ orderId, paymentId, reason }) {
    const serverNow = this.clock();
    await this.store.runTransaction(async (tx) => {
      const existing = await tx.getPayment(orderId);
      if (!existing || existing.status === 'CAPTURED_VERIFIED') return;
      await tx.updatePayment(orderId, {
        paymentId: paymentId ?? existing.paymentId,
        status: 'FAILED',
        failureReason: reason ?? 'Payment failed',
        updatedAtMillis: serverNow
      });
    });
  }

  async recordRefundOrDispute({ orderId, status, referenceId, reason }) {
    const serverNow = this.clock();
    await this.store.runTransaction(async (tx) => {
      const existing = await tx.getPayment(orderId);
      if (!existing) return;
      await tx.updatePayment(orderId, {
        status, // 'REFUNDED' or 'DISPUTED'
        refundOrDisputeId: referenceId ?? null,
        failureReason: reason ?? null,
        updatedAtMillis: serverNow
      });
    });
  }

  async grantComplimentaryMembership({ ownerId, captainId, durationHours, reason }) {
    if (!ownerId || !captainId || durationHours <= 0) throw new Error('INVALID_COMPLIMENTARY_INPUT');
    return this.store.runTransaction(async (tx) => {
      const serverNow = this.clock();
      const user = await tx.getUser(captainId);
      const currentExpiry = user?.membershipExpiryMillis ?? 0;
      const newExpiry = Math.max(currentExpiry, serverNow) + durationHours * 60 * 60 * 1000;
      const subId = `comp_${captainId}_${serverNow}`;

      const subscription = {
        id: subId,
        captainId,
        orderId: null,
        paymentId: null,
        planId: 'complimentary',
        planSnapshot: { name: 'Complimentary', priceInr: 0, durationHours },
        complimentary: true,
        grantedByOwnerId: ownerId,
        reason: reason ?? 'Owner complimentary grant',
        activatedAtMillis: serverNow,
        expiresAtMillis: newExpiry,
        status: 'ACTIVE'
      };

      await tx.saveSubscription(subId, subscription);
      await tx.updateUserMembership(captainId, {
        membershipStatus: 'ACTIVE',
        activePlanId: 'complimentary',
        membershipActivatedAtMillis: serverNow,
        membershipExpiryMillis: newExpiry,
        complimentary: true
      });
      return subscription;
    });
  }
}
