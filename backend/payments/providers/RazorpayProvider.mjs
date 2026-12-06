import { PaymentProvider } from './PaymentProvider.mjs';
import { verifyPaymentSignature } from '../razorpayCrypto.mjs';

/**
 * Isolated Razorpay extension point for future releases.
 * Remains disabled while activePaymentProvider is MANUAL_UPI.
 */
export class RazorpayProvider extends PaymentProvider {
  constructor({ enabled = false, keyId = '', keySecret = '' } = {}) {
    super();
    this.enabled = Boolean(enabled);
    this.keyId = keyId;
    this.keySecret = keySecret;
  }

  get providerId() {
    return 'RAZORPAY';
  }

  ensureEnabled() {
    if (!this.enabled) {
      throw new Error('RAZORPAY_DISABLED');
    }
  }

  async createPaymentRequest() {
    this.ensureEnabled();
    throw new Error('RAZORPAY_NOT_ACTIVE_IN_THIS_RELEASE');
  }

  async submitPaymentDetails() {
    this.ensureEnabled();
    throw new Error('RAZORPAY_NOT_ACTIVE_IN_THIS_RELEASE');
  }

  async verifyPayment({ orderId, paymentId, signature }) {
    this.ensureEnabled();
    const valid = verifyPaymentSignature({
      orderId,
      paymentId,
      signature,
      keySecret: this.keySecret
    });
    if (!valid) {
      throw new Error('INVALID_SIGNATURE');
    }
    return { verified: true };
  }
}
