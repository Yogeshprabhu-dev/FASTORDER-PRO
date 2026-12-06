/**
 * Modular payment provider interface.
 * Concrete providers: ManualUpiProvider (active), RazorpayProvider (future).
 */
export class PaymentProvider {
  get providerId() {
    throw new Error('NOT_IMPLEMENTED');
  }

  async createPaymentRequest(_params) {
    throw new Error('NOT_IMPLEMENTED');
  }

  async submitPaymentDetails(_params) {
    throw new Error('NOT_IMPLEMENTED');
  }

  async verifyPayment(_params) {
    throw new Error('NOT_IMPLEMENTED');
  }
}
