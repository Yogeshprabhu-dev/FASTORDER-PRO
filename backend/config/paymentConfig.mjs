import { PLANS } from '../payments/plans.mjs';

export function getPaymentConfig(env = process.env) {
  const razorpayEnabled = env.RAZORPAY_ENABLED === 'true';
  const requestedProvider = env.ACTIVE_PAYMENT_PROVIDER?.trim().toUpperCase();
  const activePaymentProvider =
    razorpayEnabled && requestedProvider === 'RAZORPAY' ? 'RAZORPAY' : 'MANUAL_UPI';

  const upiId = env.FASTORDER_UPI_ID?.trim() || '';
  const upiPayeeName = env.FASTORDER_UPI_PAYEE_NAME?.trim() || 'FASTORDER PRO';
  const paymentInstructions =
    env.FASTORDER_UPI_INSTRUCTIONS?.trim() ||
    '1. Pay the exact plan amount using the FASTORDER PRO UPI QR code or UPI ID.\n' +
    '2. Copy the 12-digit UTR / UPI Transaction Reference from your UPI app.\n' +
    '3. Enter the UTR below, optionally attach your payment screenshot, and submit for admin verification.\n' +
    '4. Membership activates only after the admin verifies the credit in the bank/UPI account.';

  return Object.freeze({
    activePaymentProvider,
    razorpayEnabled,
    upiId,
    upiConfigured: Boolean(upiId),
    upiPayeeName,
    paymentInstructions,
    plans: Object.values(PLANS)
  });
}
