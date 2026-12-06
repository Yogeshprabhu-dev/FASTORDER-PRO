import crypto from 'node:crypto';
import { validatePlan } from './plans.mjs';
import { ManualUpiProvider, normalizeAndValidateUtr } from './providers/ManualUpiProvider.mjs';
import { RazorpayProvider } from './providers/RazorpayProvider.mjs';
import { MembershipActivationService } from './membershipActivationService.mjs';

export const ALLOWED_PAYMENT_REQUEST_STATES = Object.freeze([
  'CREATED',
  'AWAITING_PAYMENT',
  'SUBMITTED',
  'UNDER_REVIEW',
  'APPROVED',
  'REJECTED',
  'EXPIRED'
]);

export class PaymentService {
  constructor({
    store,
    configProvider,
    activationService = null,
    clock = () => Date.now()
  }) {
    this.store = store;
    this.configProvider = configProvider;
    this.clock = clock;
    this.activationService = activationService || new MembershipActivationService(clock);
    this.manualUpiProvider = new ManualUpiProvider();
  }

  getPublicConfig() {
    const cfg = this.configProvider();
    return {
      activePaymentProvider: cfg.activePaymentProvider,
      razorpayEnabled: cfg.razorpayEnabled,
      upiId: cfg.upiId,
      upiConfigured: cfg.upiConfigured,
      upiPayeeName: cfg.upiPayeeName,
      paymentInstructions: cfg.paymentInstructions,
      plans: cfg.plans
    };
  }

  resolveActiveProvider(clientRequestedProvider = null) {
    const cfg = this.configProvider();
    if (
      clientRequestedProvider &&
      String(clientRequestedProvider).trim().toUpperCase() !== cfg.activePaymentProvider
    ) {
      throw new Error('PAYMENT_PROVIDER_MISMATCH');
    }
    if (cfg.activePaymentProvider === 'RAZORPAY') {
      if (!cfg.razorpayEnabled) throw new Error('RAZORPAY_DISABLED');
      return new RazorpayProvider({ enabled: true });
    }
    return this.manualUpiProvider;
  }

  async createPaymentRequest({ captainUid, captainId = captainUid, planId, clientRequestedProvider = null }) {
    if (!captainUid) throw new Error('UNAUTHORIZED');
    const plan = validatePlan(planId);
    if (!plan) throw new Error('INVALID_PLAN');

    const provider = this.resolveActiveProvider(clientRequestedProvider);
    const nowMillis = this.clock();
    const paymentRequestId = `pr_${crypto.randomUUID().replace(/-/g, '').slice(0, 20)}`;

    const record = await provider.createPaymentRequest({
      paymentRequestId,
      captainUid,
      captainId,
      plan,
      nowMillis
    });

    await this.store.savePaymentRequest(paymentRequestId, record);
    return record;
  }

  async attachScreenshot({ captainUid, paymentRequestId, screenshotStoragePath }) {
    if (!captainUid) throw new Error('UNAUTHORIZED');
    const expectedPrefix = `payment_proofs/${captainUid}/${paymentRequestId}/`;
    if (
      typeof screenshotStoragePath !== 'string' ||
      !screenshotStoragePath.startsWith(expectedPrefix) ||
      screenshotStoragePath.includes('..')
    ) {
      throw new Error('INVALID_SCREENSHOT_PATH');
    }

    return this.store.runTransaction(async (tx) => {
      const req = await tx.getPaymentRequest(paymentRequestId);
      if (!req) throw new Error('PAYMENT_REQUEST_NOT_FOUND');
      if (req.captainUid !== captainUid) throw new Error('FORBIDDEN_PAYMENT_REQUEST');
      if (!['CREATED', 'AWAITING_PAYMENT', 'SUBMITTED'].includes(req.status)) {
        throw new Error('INVALID_PAYMENT_STATE_TRANSITION');
      }
      const nowMillis = this.clock();
      await tx.updatePaymentRequest(paymentRequestId, {
        screenshotStoragePath,
        updatedAtMillis: nowMillis
      });
      return { ...req, screenshotStoragePath, updatedAtMillis: nowMillis };
    });
  }

  async submitPaymentDetails({ captainUid, paymentRequestId, utrReference, screenshotStoragePath = null }) {
    if (!captainUid) throw new Error('UNAUTHORIZED');
    const normalizedUtr = normalizeAndValidateUtr(utrReference);
    if (screenshotStoragePath) {
      const expectedPrefix = `payment_proofs/${captainUid}/${paymentRequestId}/`;
      if (!screenshotStoragePath.startsWith(expectedPrefix) || screenshotStoragePath.includes('..')) {
        throw new Error('INVALID_SCREENSHOT_PATH');
      }
    }

    return this.store.runTransaction(async (tx) => {
      const req = await tx.getPaymentRequest(paymentRequestId);
      if (!req) throw new Error('PAYMENT_REQUEST_NOT_FOUND');
      if (req.captainUid !== captainUid) throw new Error('FORBIDDEN_PAYMENT_REQUEST');
      if (!['CREATED', 'AWAITING_PAYMENT'].includes(req.status)) {
        throw new Error('DUPLICATE_OR_INVALID_SUBMISSION');
      }

      const existingUtr = await tx.getUsedUtr(normalizedUtr);
      if (existingUtr && existingUtr.paymentRequestId !== paymentRequestId) {
        throw new Error('DUPLICATE_UTR_REFERENCE');
      }

      const nowMillis = this.clock();
      const patch = await this.manualUpiProvider.submitPaymentDetails({
        utrReference: normalizedUtr,
        screenshotStoragePath: screenshotStoragePath || req.screenshotStoragePath || null,
        nowMillis
      });

      await tx.saveUsedUtr(normalizedUtr, {
        utr: normalizedUtr,
        paymentRequestId,
        captainUid,
        status: 'SUBMITTED',
        updatedAtMillis: nowMillis
      });
      await tx.updatePaymentRequest(paymentRequestId, patch);
      return { ...req, ...patch };
    });
  }

  async approvePaymentRequest({ ownerUid, paymentRequestId, note = '' }) {
    if (!ownerUid) throw new Error('UNAUTHORIZED');

    return this.store.runTransaction(async (tx) => {
      const req = await tx.getPaymentRequest(paymentRequestId);
      if (!req) throw new Error('PAYMENT_REQUEST_NOT_FOUND');
      if (req.captainUid === ownerUid) throw new Error('SELF_APPROVAL_FORBIDDEN');
      if (req.status === 'APPROVED') throw new Error('ALREADY_APPROVED');
      if (!['SUBMITTED', 'UNDER_REVIEW'].includes(req.status)) {
        throw new Error('INVALID_PAYMENT_STATE_TRANSITION');
      }

      const plan = validatePlan(req.planId);
      if (!plan) throw new Error('INVALID_PLAN');
      if (req.amountPaise !== plan.amountPaise) throw new Error('AMOUNT_MISMATCH');

      const normalizedUtr = normalizeAndValidateUtr(req.utrReference);
      const existingUtr = await tx.getUsedUtr(normalizedUtr);
      if (
        existingUtr &&
        (existingUtr.status === 'APPROVED' || existingUtr.paymentRequestId !== paymentRequestId)
      ) {
        throw new Error('DUPLICATE_UTR_REFERENCE');
      }

      const serverNow = this.clock();
      const { subscription } = await this.activationService.activateInTransaction(tx, {
        captainId: req.captainUid,
        planId: plan.id,
        sourceReferenceId: paymentRequestId,
        paymentId: normalizedUtr,
        complimentary: false
      });

      await tx.saveUsedUtr(normalizedUtr, {
        utr: normalizedUtr,
        paymentRequestId,
        captainUid: req.captainUid,
        status: 'APPROVED',
        approvedBy: ownerUid,
        updatedAtMillis: serverNow
      });

      await tx.updatePaymentRequest(paymentRequestId, {
        status: 'APPROVED',
        reviewedAtMillis: serverNow,
        reviewedBy: ownerUid,
        membershipId: subscription.id,
        approvalNote: note?.trim() || null,
        updatedAtMillis: serverNow
      });

      await tx.savePayment(paymentRequestId, {
        orderId: paymentRequestId,
        paymentId: normalizedUtr,
        captainId: req.captainUid,
        planId: plan.id,
        planName: plan.name,
        amountPaise: plan.amountPaise,
        amountInr: plan.priceInr,
        currency: plan.currency,
        paymentProvider: req.paymentProvider || 'MANUAL_UPI',
        status: 'CAPTURED_VERIFIED',
        complimentary: false,
        createdAtMillis: req.createdAtMillis,
        updatedAtMillis: serverNow
      });

      await tx.saveAuditLog({
        actorUid: ownerUid,
        action: 'PAYMENT_REQUEST_APPROVED',
        targetId: paymentRequestId,
        reason: note?.trim() || 'Manual UPI payment verified and approved',
        previousValue: { status: req.status, utrReference: normalizedUtr },
        newValue: { status: 'APPROVED', membershipId: subscription.id, expiresAtMillis: subscription.expiresAtMillis },
        timestampMillis: serverNow
      });

      return {
        paymentRequestId,
        status: 'APPROVED',
        membershipId: subscription.id,
        expiresAtMillis: subscription.expiresAtMillis
      };
    });
  }

  async rejectPaymentRequest({ ownerUid, paymentRequestId, reason }) {
    if (!ownerUid) throw new Error('UNAUTHORIZED');
    const cleanReason = typeof reason === 'string' ? reason.trim() : '';
    if (!cleanReason) throw new Error('REJECTION_REASON_REQUIRED');

    return this.store.runTransaction(async (tx) => {
      const req = await tx.getPaymentRequest(paymentRequestId);
      if (!req) throw new Error('PAYMENT_REQUEST_NOT_FOUND');
      if (req.status === 'APPROVED') throw new Error('CANNOT_REJECT_APPROVED_PAYMENT');
      if (!['SUBMITTED', 'UNDER_REVIEW', 'AWAITING_PAYMENT'].includes(req.status)) {
        throw new Error('INVALID_PAYMENT_STATE_TRANSITION');
      }

      const serverNow = this.clock();
      if (req.utrReference) {
        const existingUtr = await tx.getUsedUtr(req.utrReference);
        if (existingUtr && existingUtr.paymentRequestId === paymentRequestId && existingUtr.status !== 'APPROVED') {
          await tx.deleteUsedUtr(req.utrReference);
        }
      }

      await tx.updatePaymentRequest(paymentRequestId, {
        status: 'REJECTED',
        rejectionReason: cleanReason,
        reviewedAtMillis: serverNow,
        reviewedBy: ownerUid,
        updatedAtMillis: serverNow
      });

      await tx.saveAuditLog({
        actorUid: ownerUid,
        action: 'PAYMENT_REQUEST_REJECTED',
        targetId: paymentRequestId,
        reason: cleanReason,
        previousValue: { status: req.status },
        newValue: { status: 'REJECTED', rejectionReason: cleanReason },
        timestampMillis: serverNow
      });

      return { paymentRequestId, status: 'REJECTED', rejectionReason: cleanReason };
    });
  }

  async listCaptainPaymentRequests(captainUid) {
    if (!captainUid) throw new Error('UNAUTHORIZED');
    return this.store.listPaymentRequestsByCaptain(captainUid);
  }

  async listOwnerPaymentRequests({ status = '', query = '' } = {}) {
    return this.store.listPaymentRequestsForOwner({ status, query });
  }
}
