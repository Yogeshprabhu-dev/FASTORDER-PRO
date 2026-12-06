import { verifyWebhookSignature } from '../payments/razorpayCrypto.mjs';

export async function handleRazorpayWebhook({
  rawBody,
  signature,
  webhookSecret,
  eventId,
  payload,
  membershipService,
  webhookStore
}) {
  if (!verifyWebhookSignature({ rawBody, signature, webhookSecret })) {
    return { status: 401, body: { error: 'INVALID_WEBHOOK_SIGNATURE' } };
  }

  if (eventId && (await webhookStore.hasProcessedEvent(eventId))) {
    return { status: 200, body: { status: 'DUPLICATE_EVENT_IGNORED' } };
  }

  const eventType = payload?.event;
  const paymentEntity = payload?.payload?.payment?.entity;
  const refundEntity = payload?.payload?.refund?.entity;
  const disputeEntity = payload?.payload?.dispute?.entity;

  switch (eventType) {
    case 'payment.captured': {
      const orderId = paymentEntity?.order_id;
      const paymentId = paymentEntity?.id;
      const captainId = paymentEntity?.notes?.captainId;
      const planId = paymentEntity?.notes?.planId;
      if (orderId && paymentId && captainId && planId) {
        await membershipService.activateFromVerifiedPayment({ captainId, orderId, paymentId, planId });
      }
      break;
    }
    case 'payment.failed': {
      await membershipService.recordPaymentFailure({
        orderId: paymentEntity?.order_id,
        paymentId: paymentEntity?.id,
        reason: paymentEntity?.error_description ?? 'Webhook payment failed'
      });
      break;
    }
    case 'refund.processed': {
      await membershipService.recordRefundOrDispute({
        orderId: refundEntity?.payment_id ?? paymentEntity?.order_id,
        status: 'REFUNDED',
        referenceId: refundEntity?.id,
        reason: 'Refund processed'
      });
      break;
    }
    case 'payment.dispute.created': {
      await membershipService.recordRefundOrDispute({
        orderId: disputeEntity?.payment_id ?? paymentEntity?.order_id,
        status: 'DISPUTED',
        referenceId: disputeEntity?.id,
        reason: disputeEntity?.reason_code ?? 'Dispute opened'
      });
      break;
    }
    default:
      break;
  }

  if (eventId) {
    await webhookStore.markEventProcessed(eventId);
  }

  return { status: 200, body: { status: 'OK' } };
}
