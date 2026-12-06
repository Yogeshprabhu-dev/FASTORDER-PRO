/**
 * Express 4 async route wrapper to prevent unhandled promise rejections from crashing Node.js.
 */
export function asyncRoute(fn) {
  return (req, res, next) => Promise.resolve(fn(req, res, next)).catch(next);
}

/**
 * Handler for GET /api/payments/requests with sanitized 500 error handling on Firestore failure.
 */
export function createListPaymentRequestsHandler({ paymentService, logger = console }) {
  return async (req, res) => {
    try {
      const requests = await paymentService.listCaptainPaymentRequests(req.user.uid);
      res.json({ requests });
    } catch (err) {
      logger.error('Failed to list captain payment requests:', err?.message || 'Unknown error');
      res.status(500).json({ error: 'PAYMENT_REQUESTS_FETCH_FAILED' });
    }
  };
}
