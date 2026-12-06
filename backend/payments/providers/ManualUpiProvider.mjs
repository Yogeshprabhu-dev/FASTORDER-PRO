import { PaymentProvider } from './PaymentProvider.mjs';

const UTR_REGEX = /^[A-Z0-9]{6,36}$/;

export function normalizeAndValidateUtr(rawUtr) {
  if (typeof rawUtr !== 'string') {
    throw new Error('INVALID_UTR_REFERENCE');
  }
  const normalized = rawUtr.trim().replace(/\s+/g, '').toUpperCase();
  if (!UTR_REGEX.test(normalized)) {
    throw new Error('INVALID_UTR_REFERENCE');
  }
  return normalized;
}

export class ManualUpiProvider extends PaymentProvider {
  get providerId() {
    return 'MANUAL_UPI';
  }

  async createPaymentRequest({ paymentRequestId, captainUid, captainId, plan, nowMillis }) {
    return {
      paymentRequestId,
      captainUid,
      captainId,
      planId: plan.id,
      planName: plan.name,
      amountPaise: plan.amountPaise,
      amountInr: plan.priceInr,
      currency: plan.currency,
      paymentProvider: this.providerId,
      utrReference: null,
      screenshotStoragePath: null,
      status: 'AWAITING_PAYMENT',
      createdAtMillis: nowMillis,
      submittedAtMillis: null,
      reviewedAtMillis: null,
      reviewedBy: null,
      rejectionReason: null,
      membershipId: null,
      updatedAtMillis: nowMillis
    };
  }

  async submitPaymentDetails({ utrReference, screenshotStoragePath = null, nowMillis }) {
    const normalizedUtr = normalizeAndValidateUtr(utrReference);
    return {
      utrReference: normalizedUtr,
      screenshotStoragePath: screenshotStoragePath || null,
      status: 'SUBMITTED',
      submittedAtMillis: nowMillis,
      updatedAtMillis: nowMillis
    };
  }

  async verifyPayment() {
    // Manual UPI cannot be self-verified by captain; requires owner approval.
    throw new Error('MANUAL_APPROVAL_REQUIRED');
  }
}
