import express from 'express';
import admin from 'firebase-admin';
import { validatePlan } from './payments/plans.mjs';
import { verifyPaymentSignature } from './payments/razorpayCrypto.mjs';
import { MembershipService } from './payments/membershipService.mjs';
import { handleRazorpayWebhook } from './webhooks/webhookHandler.mjs';
import { OwnerService } from './owner-security/ownerService.mjs';
import { SupportService } from './support/supportService.mjs';
import { RateLimiter, rateLimitMiddleware } from './security/rateLimiter.mjs';
import { parseFirebaseServiceAccount, validateProductionEnv } from './config/envValidation.mjs';

validateProductionEnv(process.env);

if (!admin.apps.length) {
  const serviceAccount = parseFirebaseServiceAccount(process.env);
  if (serviceAccount) {
    admin.initializeApp({
      credential: admin.credential.cert(serviceAccount)
    });
  } else {
    admin.initializeApp();
  }
}

const db = admin.firestore();
const RAZORPAY_KEY_ID = process.env.RAZORPAY_KEY_ID || '';
const RAZORPAY_KEY_SECRET = process.env.RAZORPAY_KEY_SECRET || '';
const RAZORPAY_WEBHOOK_SECRET = process.env.RAZORPAY_WEBHOOK_SECRET || '';

const firestoreStore = {
  async savePayment(orderId, data) {
    await db.collection('payments').doc(orderId).set(data, { merge: true });
  },
  async runTransaction(fn) {
    return db.runTransaction(async (t) => {
      const txAdapter = {
        async getPayment(orderId) {
          const snap = await t.get(db.collection('payments').doc(orderId));
          return snap.exists ? snap.data() : null;
        },
        async updatePayment(orderId, patch) {
          t.update(db.collection('payments').doc(orderId), patch);
        },
        async getUser(uid) {
          const snap = await t.get(db.collection('users').doc(uid));
          return snap.exists ? snap.data() : null;
        },
        async updateUserMembership(uid, patch) {
          t.update(db.collection('users').doc(uid), {
            membershipStatus: patch.membershipStatus,
            activePlanId: patch.activePlanId,
            membershipActivatedAtMillis: patch.membershipActivatedAtMillis,
            membershipExpiryAt: admin.firestore.Timestamp.fromMillis(patch.membershipExpiryMillis),
            membershipExpiryMillis: patch.membershipExpiryMillis,
            complimentary: patch.complimentary,
            updatedAt: admin.firestore.FieldValue.serverTimestamp()
          });
        },
        async getSubscriptionByOrderId(orderId) {
          const snap = await t.get(db.collection('subscriptions').doc(`sub_${orderId}`));
          return snap.exists ? snap.data() : null;
        },
        async saveSubscription(subId, data) {
          t.set(db.collection('subscriptions').doc(subId), data);
        }
      };
      return fn(txAdapter);
    });
  }
};

const ownerStore = {
  async getOwnerAccount(uid) {
    const snap = await db.collection('owner_accounts').doc(uid).get();
    return snap.exists ? snap.data() : null;
  },
  async listOwnerAccounts() {
    const snap = await db.collection('owner_accounts').get();
    return snap.docs.map((d) => d.data());
  },
  async saveOwnerAccount(uid, data) {
    await db.collection('owner_accounts').doc(uid).set(data);
  },
  async listCaptains() {
    const snap = await db.collection('users').where('role', '==', 'captain').get();
    return snap.docs.map((d) => ({ uid: d.id, ...d.data() }));
  },
  async getCaptain(uid) {
    const snap = await db.collection('users').doc(uid).get();
    return snap.exists ? { uid: snap.id, ...snap.data() } : null;
  },
  async updateCaptain(uid, patch) {
    await db.collection('users').doc(uid).update({
      ...patch,
      updatedAt: admin.firestore.FieldValue.serverTimestamp()
    });
  },
  async saveSubscription(subId, data) {
    await db.collection('subscriptions').doc(subId).set(data);
  },
  async listPayments() {
    const snap = await db.collection('payments').orderBy('createdAtMillis', 'desc').limit(300).get();
    return snap.docs.map((d) => d.data());
  },
  async getPlan(planId) {
    const snap = await db.collection('plans').doc(planId).get();
    return snap.exists ? snap.data() : null;
  },
  async savePlan(planId, data) {
    await db.collection('plans').doc(planId).set(data);
  },
  async listSupportTickets() {
    const snap = await db.collection('support_tickets').orderBy('createdAtMillis', 'desc').limit(200).get();
    return snap.docs.map((d) => ({ id: d.id, ...d.data() }));
  },
  async getSupportTicket(id) {
    const snap = await db.collection('support_tickets').doc(id).get();
    return snap.exists ? { id: snap.id, ...snap.data() } : null;
  },
  async updateSupportTicket(id, patch) {
    await db.collection('support_tickets').doc(id).update(patch);
  },
  async addSupportMessage(msg) {
    await db.collection('support_messages').add(msg);
  },
  async getPlatformSettings() {
    const snap = await db.collection('platform_settings').doc('global').get();
    return snap.exists ? snap.data() : {};
  },
  async savePlatformSettings(data) {
    await db.collection('platform_settings').doc('global').set(data, { merge: true });
  },
  async saveAnnouncement(id, data) {
    await db.collection('announcements').doc(id).set(data);
  },
  async appendAuditLog(entry) {
    await db.collection('audit_logs').doc(entry.id).set(entry);
  },
  async listAuditLogs(limit) {
    const snap = await db.collection('audit_logs').orderBy('timestampMillis', 'desc').limit(limit).get();
    return snap.docs.map((d) => d.data());
  }
};

const webhookStore = {
  async hasProcessedEvent(eventId) {
    const doc = await db.collection('processed_webhooks').doc(eventId).get();
    return doc.exists;
  },
  async markEventProcessed(eventId) {
    await db.collection('processed_webhooks').doc(eventId).set({
      processedAt: admin.firestore.FieldValue.serverTimestamp()
    });
  }
};

const membershipService = new MembershipService(firestoreStore);
const ownerService = new OwnerService(ownerStore);

const supportStore = {
  async getSupportConfig() {
    const snap = await db.collection('platform_settings').doc('support').get();
    return snap.exists ? snap.data() : {};
  },
  async saveSupportConfig(data) {
    await db.collection('platform_settings').doc('support').set(data, { merge: true });
  },
  async findTicketByClientRequestId(captainId, reqId) {
    const snap = await db.collection('support_tickets')
      .where('captainId', '==', captainId)
      .where('clientRequestId', '==', reqId)
      .limit(1)
      .get();
    return snap.empty ? null : { id: snap.docs[0].id, ...snap.docs[0].data() };
  },
  async saveTicket(id, data) {
    await db.collection('support_tickets').doc(id).set(data);
  },
  async getTicket(id) {
    const snap = await db.collection('support_tickets').doc(id).get();
    return snap.exists ? { id: snap.id, ...snap.data() } : null;
  },
  async updateTicket(id, patch) {
    await db.collection('support_tickets').doc(id).update(patch);
  },
  async listTicketsByCaptain(captainId) {
    const snap = await db.collection('support_tickets').where('captainId', '==', captainId).get();
    return snap.docs.map((d) => ({ id: d.id, ...d.data() }));
  },
  async listAllTickets() {
    const snap = await db.collection('support_tickets').get();
    return snap.docs.map((d) => ({ id: d.id, ...d.data() }));
  },
  async addMessage(msg) {
    await db.collection('support_messages').doc(msg.id).set(msg);
  },
  async listMessagesForTicket(ticketId) {
    const snap = await db.collection('support_messages').where('ticketId', '==', ticketId).get();
    return snap.docs.map((d) => ({ id: d.id, ...d.data() }));
  },
  async saveInternalNote(ticketId, data) {
    await db.collection('support_internal_notes').doc(ticketId).set(data);
  },
  async getInternalNote(ticketId) {
    const snap = await db.collection('support_internal_notes').doc(ticketId).get();
    return snap.exists ? snap.data() : null;
  },
  async listFaqs() {
    const snap = await db.collection('faqs').get();
    return snap.docs.map((d) => ({ id: d.id, ...d.data() }));
  },
  async saveFaq(id, data) {
    await db.collection('faqs').doc(id).set(data);
  },
  async deleteFaq(id) {
    await db.collection('faqs').doc(id).delete();
  }
};

const supportService = new SupportService(supportStore, ownerService);

async function requireAuth(req, res, next) {
  const header = req.headers.authorization || '';
  const token = header.startsWith('Bearer ') ? header.slice(7) : null;
  if (!token) return res.status(401).json({ error: 'MISSING_AUTH_TOKEN' });
  try {
    req.user = await admin.auth().verifyIdToken(token);
    next();
  } catch {
    res.status(401).json({ error: 'INVALID_AUTH_TOKEN' });
  }
}

function requireOwner(requireFreshAuth = false) {
  return async (req, res, next) => {
    try {
      const deviceId = req.headers['x-device-id']?.toString() || null;
      await ownerService.verifyOwnerIdentity({
        uid: req.user?.uid,
        deviceId,
        authTimeSeconds: req.user?.auth_time,
        requireFreshAuth
      });
      next();
    } catch (err) {
      const status = err.message === 'OWNER_REAUTH_REQUIRED' ? 401 : 403;
      res.status(status).json({ error: err.message });
    }
  };
}

const app = express();
const generalLimiter = new RateLimiter({ windowMs: 60_000, maxRequests: 60 });
const sensitiveLimiter = new RateLimiter({ windowMs: 60_000, maxRequests: 25 });

app.set('trust proxy', 1);
app.disable('x-powered-by');
app.use((_req, res, next) => {
  res.setHeader('X-Content-Type-Options', 'nosniff');
  res.setHeader('X-Frame-Options', 'DENY');
  res.setHeader('Cache-Control', 'no-store');
  next();
});

app.get('/health', (_req, res) => {
  res.status(200).json({ status: 'ok' });
});

// Raw body required for Razorpay webhook HMAC verification
app.post('/api/webhooks/razorpay', express.raw({ type: 'application/json', limit: '128kb' }), async (req, res) => {
  const rawBody = req.body.toString('utf8');
  const signature = req.headers['x-razorpay-signature'];
  const eventId = req.headers['x-razorpay-event-id'];
  const payload = JSON.parse(rawBody || '{}');

  const result = await handleRazorpayWebhook({
    rawBody,
    signature,
    webhookSecret: RAZORPAY_WEBHOOK_SECRET,
    eventId,
    payload,
    membershipService,
    webhookStore
  });
  res.status(result.status).json(result.body);
});

app.use(express.json({ limit: '64kb' }));
app.use('/api/payments', rateLimitMiddleware(sensitiveLimiter));
app.use('/api/owner', rateLimitMiddleware(sensitiveLimiter));
app.use('/api/support', rateLimitMiddleware(generalLimiter));

// Captain payment endpoints
app.post('/api/payments/create-order', requireAuth, async (req, res) => {
  const plan = validatePlan(req.body?.planId);
  if (!plan) return res.status(400).json({ error: 'INVALID_PLAN' });
  if (!RAZORPAY_KEY_ID || !RAZORPAY_KEY_SECRET) {
    return res.status(503).json({ error: 'PAYMENT_GATEWAY_NOT_CONFIGURED' });
  }

  const authHeader = Buffer.from(`${RAZORPAY_KEY_ID}:${RAZORPAY_KEY_SECRET}`).toString('base64');
  const rzpRes = await fetch('https://api.razorpay.com/v1/orders', {
    method: 'POST',
    headers: {
      Authorization: `Basic ${authHeader}`,
      'Content-Type': 'application/json'
    },
    body: JSON.stringify({
      amount: plan.amountPaise,
      currency: plan.currency,
      receipt: `fop_${req.user.uid.slice(0, 12)}_${Date.now()}`,
      notes: { captainId: req.user.uid, planId: plan.id }
    })
  });

  if (!rzpRes.ok) return res.status(502).json({ error: 'RAZORPAY_ORDER_FAILED' });
  const order = await rzpRes.json();
  await membershipService.recordOrderCreated({
    captainId: req.user.uid,
    orderId: order.id,
    planId: plan.id
  });

  res.json({
    orderId: order.id,
    amountPaise: plan.amountPaise,
    currency: plan.currency,
    keyId: RAZORPAY_KEY_ID
  });
});

app.post('/api/payments/verify', requireAuth, async (req, res) => {
  if (!RAZORPAY_KEY_SECRET) {
    return res.status(503).json({ error: 'PAYMENT_GATEWAY_NOT_CONFIGURED' });
  }
  const { orderId, paymentId, signature, planId } = req.body || {};
  const valid = verifyPaymentSignature({
    orderId,
    paymentId,
    signature,
    keySecret: RAZORPAY_KEY_SECRET
  });
  if (!valid) {
    await membershipService.recordPaymentFailure({ orderId, paymentId, reason: 'Invalid signature' });
    return res.status(400).json({ error: 'INVALID_SIGNATURE' });
  }

  const result = await membershipService.activateFromVerifiedPayment({
    captainId: req.user.uid,
    orderId,
    paymentId,
    planId
  });
  res.json(result);
});

// Private Owner Admin Panel endpoints (never accessible to captains)
app.get('/api/owner/verify', requireAuth, requireOwner(false), async (_req, res) => {
  const stats = await ownerService.getDashboardStats();
  res.json({ authorized: true, stats });
});

app.get('/api/owner/captains', requireAuth, requireOwner(false), async (req, res) => {
  const captains = await ownerService.searchCaptains(req.query?.q?.toString() || '');
  res.json({ captains });
});

app.post('/api/owner/captains/:uid/status', requireAuth, requireOwner(true), async (req, res) => {
  try {
    const result = await ownerService.setCaptainAccountStatus({
      ownerUid: req.user.uid,
      captainId: req.params.uid,
      accountStatus: req.body?.accountStatus,
      reason: req.body?.reason
    });
    res.json(result);
  } catch (err) {
    res.status(400).json({ error: err.message });
  }
});

app.post('/api/owner/captains/:uid/membership', requireAuth, requireOwner(true), async (req, res) => {
  try {
    const result = await ownerService.manageCaptainMembership({
      ownerUid: req.user.uid,
      captainId: req.params.uid,
      operation: req.body?.operation,
      durationHours: Number(req.body?.durationHours ?? 24),
      planId: req.body?.planId || 'custom',
      reason: req.body?.reason,
      internalNote: req.body?.internalNote || ''
    });
    res.json(result);
  } catch (err) {
    res.status(400).json({ error: err.message });
  }
});

app.post('/api/owner/plans', requireAuth, requireOwner(true), async (req, res) => {
  try {
    const plan = await ownerService.savePlan({
      ownerUid: req.user.uid,
      planId: req.body?.planId,
      name: req.body?.name,
      priceInr: Number(req.body?.priceInr),
      durationHours: Number(req.body?.durationHours),
      enabled: req.body?.enabled,
      promotional: req.body?.promotional,
      reason: req.body?.reason
    });
    res.json({ plan });
  } catch (err) {
    res.status(400).json({ error: err.message });
  }
});

app.get('/api/owner/payments', requireAuth, requireOwner(false), async (req, res) => {
  const payments = await ownerService.searchPayments({
    query: req.query?.q?.toString() || '',
    status: req.query?.status?.toString() || ''
  });
  res.json({ payments });
});

app.get('/api/owner/support', requireAuth, requireOwner(false), async (req, res) => {
  const tickets = await supportService.listAllTicketsForOwner({
    query: req.query?.q?.toString() || '',
    status: req.query?.status?.toString() || '',
    category: req.query?.category?.toString() || '',
    limit: req.query?.limit,
    offset: req.query?.offset
  });
  res.json({ tickets });
});

app.post('/api/owner/support/:ticketId/reply', requireAuth, requireOwner(false), async (req, res) => {
  try {
    const result = await supportService.replyAsOwner({
      ownerUid: req.user.uid,
      ticketId: req.params.ticketId,
      replyMessage: req.body?.replyMessage || '',
      status: req.body?.status,
      internalNote: req.body?.privateNote || req.body?.internalNote || ''
    });
    res.json(result);
  } catch (err) {
    res.status(400).json({ error: err.message });
  }
});

app.post('/api/owner/support/config', requireAuth, requireOwner(false), async (req, res) => {
  const updated = await supportService.updateSupportConfig({
    ownerUid: req.user.uid,
    whatsappNumber: req.body?.whatsappNumber || '',
    supportPhoneNumber: req.body?.supportPhoneNumber || '',
    defaultWhatsappMessage: req.body?.defaultWhatsappMessage || ''
  });
  res.json({ config: updated });
});

app.get('/api/owner/faqs', requireAuth, requireOwner(false), async (_req, res) => {
  const faqs = await supportService.listAllFaqsForOwner();
  res.json({ faqs });
});

app.post('/api/owner/faqs', requireAuth, requireOwner(false), async (req, res) => {
  try {
    const faq = await supportService.saveFaq({
      ownerUid: req.user.uid,
      id: req.body?.id || null,
      category: req.body?.category || 'General',
      question: req.body?.question || '',
      answer: req.body?.answer || '',
      published: req.body?.published ?? true,
      orderIndex: req.body?.orderIndex ?? 0
    });
    res.json({ faq });
  } catch (err) {
    res.status(400).json({ error: err.message });
  }
});

app.delete('/api/owner/faqs/:faqId', requireAuth, requireOwner(false), async (req, res) => {
  try {
    const result = await supportService.deleteFaq({ ownerUid: req.user.uid, faqId: req.params.faqId });
    res.json(result);
  } catch (err) {
    res.status(400).json({ error: err.message });
  }
});

// Captain support endpoints (UID strictly derived from verified Firebase token)
app.get('/api/support/config', requireAuth, async (_req, res) => {
  const config = await supportService.getSupportConfig();
  res.json({ config });
});

app.get('/api/support/faqs', requireAuth, async (_req, res) => {
  const faqs = await supportService.listPublishedFaqs();
  res.json({ faqs });
});

app.get('/api/support/tickets', requireAuth, async (req, res) => {
  const tickets = await supportService.listCaptainTickets({
    captainId: req.user.uid,
    limit: req.query?.limit,
    offset: req.query?.offset
  });
  res.json({ tickets });
});

app.post('/api/support/tickets', requireAuth, async (req, res) => {
  try {
    const result = await supportService.createTicket({
      captainId: req.user.uid,
      category: req.body?.category,
      subject: req.body?.subject,
      description: req.body?.description,
      orderReference: req.body?.orderReference || '',
      clientRequestId: req.body?.clientRequestId || ''
    });
    res.status(result.duplicate ? 200 : 201).json(result);
  } catch (err) {
    res.status(400).json({ error: err.message });
  }
});

app.get('/api/support/tickets/:ticketId', requireAuth, async (req, res) => {
  try {
    const detail = await supportService.getCaptainTicketDetail({
      captainId: req.user.uid,
      ticketId: req.params.ticketId
    });
    res.json(detail);
  } catch (err) {
    const status = err.message === 'FORBIDDEN_TICKET_ACCESS' ? 403 : 404;
    res.status(status).json({ error: err.message });
  }
});

app.post('/api/support/tickets/:ticketId/reply', requireAuth, async (req, res) => {
  try {
    const result = await supportService.replyAsCaptain({
      captainId: req.user.uid,
      ticketId: req.params.ticketId,
      message: req.body?.message || ''
    });
    res.json(result);
  } catch (err) {
    const status = err.message === 'FORBIDDEN_TICKET_ACCESS' ? 403 : 400;
    res.status(status).json({ error: err.message });
  }
});

app.post('/api/support/tickets/:ticketId/close', requireAuth, async (req, res) => {
  try {
    const result = await supportService.closeTicketAsCaptain({
      captainId: req.user.uid,
      ticketId: req.params.ticketId
    });
    res.json(result);
  } catch (err) {
    const status = err.message === 'FORBIDDEN_TICKET_ACCESS' ? 403 : 400;
    res.status(status).json({ error: err.message });
  }
});

app.post('/api/owner/platform-settings', requireAuth, requireOwner(true), async (req, res) => {
  try {
    const updated = await ownerService.updatePlatformSettings({
      ownerUid: req.user.uid,
      settings: req.body?.settings || {},
      reason: req.body?.reason
    });
    res.json({ settings: updated });
  } catch (err) {
    res.status(400).json({ error: err.message });
  }
});

app.post('/api/owner/announcements', requireAuth, requireOwner(false), async (req, res) => {
  try {
    const item = await ownerService.publishAnnouncement({
      ownerUid: req.user.uid,
      title: req.body?.title,
      body: req.body?.body,
      active: req.body?.active ?? true
    });
    res.json({ announcement: item });
  } catch (err) {
    res.status(400).json({ error: err.message });
  }
});

app.get('/api/owner/audit-logs', requireAuth, requireOwner(false), async (_req, res) => {
  const logs = await ownerService.listAuditLogs(100);
  res.json({ logs });
});

const port = process.env.PORT || 8080;

app.use((err, _req, res, _next) => {
  console.error('Unhandled backend error:', err?.message || 'Unknown');
  res.status(500).json({ error: 'INTERNAL_SERVER_ERROR' });
});

app.listen(port, '0.0.0.0', () => {
  console.log(`FASTORDER PRO backend listening on 0.0.0.0:${port}`);
});
