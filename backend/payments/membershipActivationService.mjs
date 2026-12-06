import { validatePlan } from './plans.mjs';

/**
 * Single trusted server-side membership activation service shared by
 * Manual UPI admin approval and future Razorpay verification/webhooks.
 */
export class MembershipActivationService {
  constructor(clock = () => Date.now()) {
    this.clock = clock;
  }

  /**
   * Executes membership activation inside an existing Firestore transaction.
   * Caller must have already verified payment authorization and idempotency.
   */
  async activateInTransaction(tx, { captainId, planId, sourceReferenceId, paymentId = null, complimentary = false }) {
    const plan = validatePlan(planId);
    if (!plan) throw new Error('INVALID_PLAN');
    if (!captainId) throw new Error('INVALID_CAPTAIN_ID');

    const serverNow = this.clock();
    const user = await tx.getUser(captainId);
    if (!user) throw new Error('CAPTAIN_NOT_FOUND');

    const currentExpiry = user.membershipExpiryMillis ?? 0;
    const baseTime = Math.max(currentExpiry, serverNow);
    const newExpiry = baseTime + plan.durationHours * 60 * 60 * 1000;

    const subscriptionId = `sub_${sourceReferenceId}`;
    const subscription = {
      id: subscriptionId,
      captainId,
      orderId: sourceReferenceId,
      paymentId,
      planId: plan.id,
      planSnapshot: {
        name: plan.name,
        priceInr: plan.priceInr,
        durationHours: plan.durationHours
      },
      complimentary,
      activatedAtMillis: serverNow,
      expiresAtMillis: newExpiry,
      status: 'ACTIVE'
    };

    await tx.saveSubscription(subscriptionId, subscription);
    await tx.updateUserMembership(captainId, {
      membershipStatus: 'ACTIVE',
      activePlanId: plan.id,
      membershipActivatedAtMillis: serverNow,
      membershipExpiryMillis: newExpiry,
      complimentary
    });

    return { subscription, activatedAtMillis: serverNow, expiresAtMillis: newExpiry };
  }
}
