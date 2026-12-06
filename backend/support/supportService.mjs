export const SUPPORT_CATEGORIES = Object.freeze([
  'Login and Account',
  'Membership and Payment',
  'Order Detection',
  'Automatic Acceptance',
  'App Permissions',
  'Technical Problem',
  'Other'
]);

export const TICKET_STATUSES = Object.freeze([
  'OPEN',
  'IN_PROGRESS',
  'WAITING_FOR_CAPTAIN',
  'RESOLVED',
  'CLOSED'
]);

export function sanitizeText(value, maxLength = 1000) {
  if (typeof value !== 'string') return '';
  return value.replace(/[\u0000-\u001F\u007F]/g, ' ').trim().slice(0, maxLength);
}

export class SupportService {
  constructor(store, ownerService = null, clock = () => Date.now()) {
    this.store = store;
    this.ownerService = ownerService;
    this.clock = clock;
  }

  async getSupportConfig() {
    const cfg = await this.store.getSupportConfig();
    return {
      whatsappNumber: cfg?.whatsappNumber || '',
      supportPhoneNumber: cfg?.supportPhoneNumber || '',
      defaultWhatsappMessage:
        cfg?.defaultWhatsappMessage || 'Hello FASTORDER PRO Support, I need assistance.'
    };
  }

  async updateSupportConfig({ ownerUid, whatsappNumber, supportPhoneNumber, defaultWhatsappMessage }) {
    const cleanWa = sanitizeText(whatsappNumber, 20).replace(/[^0-9+]/g, '');
    const cleanPhone = sanitizeText(supportPhoneNumber, 20).replace(/[^0-9+]/g, '');
    const cleanMsg = sanitizeText(defaultWhatsappMessage, 300);

    const next = {
      whatsappNumber: cleanWa,
      supportPhoneNumber: cleanPhone,
      defaultWhatsappMessage: cleanMsg || 'Hello FASTORDER PRO Support, I need assistance.',
      updatedAtMillis: this.clock()
    };
    await this.store.saveSupportConfig(next);
    if (this.ownerService) {
      await this.ownerService.writeAuditLog({
        actorUid: ownerUid,
        action: 'SUPPORT_CONFIG_UPDATED',
        targetId: 'support_config',
        reason: 'Updated support contact settings',
        previousValue: null,
        newValue: next
      });
    }
    return next;
  }

  async createTicket({ captainId, category, subject, description, orderReference = '', clientRequestId = '' }) {
    if (!captainId) throw new Error('UNAUTHENTICATED');
    const cleanCategory = SUPPORT_CATEGORIES.includes(category) ? category : null;
    if (!cleanCategory) throw new Error('INVALID_CATEGORY');

    const cleanSubject = sanitizeText(subject, 140);
    const cleanDescription = sanitizeText(description, 2000);
    const cleanOrderRef = sanitizeText(orderReference, 64);
    const cleanReqId = sanitizeText(clientRequestId, 80);

    if (cleanSubject.length < 3) throw new Error('SUBJECT_TOO_SHORT');
    if (cleanDescription.length < 5) throw new Error('DESCRIPTION_TOO_SHORT');

    // Idempotency guard: avoid duplicate ticket creation on retry
    if (cleanReqId) {
      const existing = await this.store.findTicketByClientRequestId(captainId, cleanReqId);
      if (existing) {
        return { duplicate: true, ticket: this.stripPrivateFields(existing) };
      }
    }

    const now = this.clock();
    const ticketId = `tkt_${now}_${Math.random().toString(36).slice(2, 8)}`;
    const ticket = {
      id: ticketId,
      captainId,
      category: cleanCategory,
      subject: cleanSubject,
      description: cleanDescription,
      orderReference: cleanOrderRef,
      clientRequestId: cleanReqId,
      status: 'OPEN',
      createdAtMillis: now,
      updatedAtMillis: now
    };
    await this.store.saveTicket(ticketId, ticket);
    await this.store.addMessage({
      id: `msg_${now}_${Math.random().toString(36).slice(2, 7)}`,
      ticketId,
      captainId,
      senderRole: 'captain',
      senderUid: captainId,
      message: cleanDescription,
      createdAtMillis: now
    });

    return { duplicate: false, ticket: this.stripPrivateFields(ticket) };
  }

  async listCaptainTickets({ captainId, limit = 20, offset = 0 }) {
    if (!captainId) throw new Error('UNAUTHENTICATED');
    const safeLimit = Math.min(Math.max(Number(limit) || 20, 1), 50);
    const safeOffset = Math.max(Number(offset) || 0, 0);
    const all = await this.store.listTicketsByCaptain(captainId);
    return all
      .sort((a, b) => (b.updatedAtMillis ?? 0) - (a.updatedAtMillis ?? 0))
      .slice(safeOffset, safeOffset + safeLimit)
      .map((t) => this.stripPrivateFields(t));
  }

  async getCaptainTicketDetail({ captainId, ticketId }) {
    if (!captainId) throw new Error('UNAUTHENTICATED');
    const ticket = await this.store.getTicket(ticketId);
    if (!ticket) throw new Error('TICKET_NOT_FOUND');
    if (ticket.captainId !== captainId) throw new Error('FORBIDDEN_TICKET_ACCESS');

    const messages = await this.store.listMessagesForTicket(ticketId);
    return {
      ticket: this.stripPrivateFields(ticket),
      messages: messages.sort((a, b) => (a.createdAtMillis ?? 0) - (b.createdAtMillis ?? 0))
    };
  }

  async replyAsCaptain({ captainId, ticketId, message }) {
    if (!captainId) throw new Error('UNAUTHENTICATED');
    const ticket = await this.store.getTicket(ticketId);
    if (!ticket) throw new Error('TICKET_NOT_FOUND');
    if (ticket.captainId !== captainId) throw new Error('FORBIDDEN_TICKET_ACCESS');
    if (ticket.status === 'CLOSED') throw new Error('TICKET_CLOSED');

    const cleanMsg = sanitizeText(message, 2000);
    if (cleanMsg.length < 1) throw new Error('EMPTY_MESSAGE');

    const now = this.clock();
    await this.store.addMessage({
      id: `msg_${now}_${Math.random().toString(36).slice(2, 7)}`,
      ticketId,
      captainId,
      senderRole: 'captain',
      senderUid: captainId,
      message: cleanMsg,
      createdAtMillis: now
    });
    const nextStatus = ticket.status === 'WAITING_FOR_CAPTAIN' ? 'IN_PROGRESS' : ticket.status;
    await this.store.updateTicket(ticketId, { status: nextStatus, updatedAtMillis: now });
    return { ticketId, status: nextStatus };
  }

  async closeTicketAsCaptain({ captainId, ticketId }) {
    if (!captainId) throw new Error('UNAUTHENTICATED');
    const ticket = await this.store.getTicket(ticketId);
    if (!ticket) throw new Error('TICKET_NOT_FOUND');
    if (ticket.captainId !== captainId) throw new Error('FORBIDDEN_TICKET_ACCESS');

    const now = this.clock();
    await this.store.updateTicket(ticketId, { status: 'CLOSED', updatedAtMillis: now });
    return { ticketId, status: 'CLOSED' };
  }

  // Owner ticket management
  async listAllTicketsForOwner({ query = '', status = '', category = '', limit = 50, offset = 0 }) {
    const q = query.trim().toLowerCase();
    const st = status.trim().toUpperCase();
    const cat = category.trim().toLowerCase();
    const safeLimit = Math.min(Math.max(Number(limit) || 50, 1), 100);
    const safeOffset = Math.max(Number(offset) || 0, 0);

    const all = await this.store.listAllTickets();
    const filtered = all
      .filter((t) => !st || (t.status ?? '').toUpperCase() === st)
      .filter((t) => !cat || (t.category ?? '').toLowerCase() === cat)
      .filter((t) =>
        !q ||
        (t.id ?? '').toLowerCase().includes(q) ||
        (t.captainId ?? '').toLowerCase().includes(q) ||
        (t.subject ?? '').toLowerCase().includes(q)
      )
      .sort((a, b) => (b.updatedAtMillis ?? 0) - (a.updatedAtMillis ?? 0))
      .slice(safeOffset, safeOffset + safeLimit);

    return Promise.all(
      filtered.map(async (t) => ({
        ...t,
        internalNote: (await this.store.getInternalNote(t.id))?.note || ''
      }))
    );
  }

  async replyAsOwner({ ownerUid, ticketId, replyMessage, status, internalNote = '' }) {
    const ticket = await this.store.getTicket(ticketId);
    if (!ticket) throw new Error('TICKET_NOT_FOUND');

    const cleanReply = sanitizeText(replyMessage, 2000);
    if (cleanReply.length < 1 && !status && !internalNote) throw new Error('EMPTY_OWNER_UPDATE');

    const nextStatus = status && TICKET_STATUSES.includes(status) ? status : ticket.status;
    if (status && !TICKET_STATUSES.includes(status)) throw new Error('INVALID_STATUS');

    const now = this.clock();
    if (cleanReply.length > 0) {
      await this.store.addMessage({
        id: `msg_${now}_${Math.random().toString(36).slice(2, 7)}`,
        ticketId,
        captainId: ticket.captainId,
        senderRole: 'owner',
        senderUid: ownerUid,
        message: cleanReply,
        createdAtMillis: now
      });
    }
    if (internalNote.trim().length > 0) {
      await this.store.saveInternalNote(ticketId, {
        ticketId,
        note: sanitizeText(internalNote, 2000),
        updatedBy: ownerUid,
        updatedAtMillis: now
      });
    }
    await this.store.updateTicket(ticketId, { status: nextStatus, updatedAtMillis: now });

    if (this.ownerService) {
      await this.ownerService.writeAuditLog({
        actorUid: ownerUid,
        action: 'OWNER_SUPPORT_REPLY',
        targetId: ticketId,
        reason: `Status -> ${nextStatus}`,
        previousValue: { status: ticket.status },
        newValue: { status: nextStatus }
      });
    }
    return { ticketId, status: nextStatus };
  }

  // FAQs
  async listPublishedFaqs() {
    const all = await this.store.listFaqs();
    return all
      .filter((f) => f.published === true)
      .sort((a, b) => (a.orderIndex ?? 0) - (b.orderIndex ?? 0));
  }

  async listAllFaqsForOwner() {
    const all = await this.store.listFaqs();
    return all.sort((a, b) => (a.orderIndex ?? 0) - (b.orderIndex ?? 0));
  }

  async saveFaq({ ownerUid, id = null, category, question, answer, published = true, orderIndex = 0 }) {
    const cleanCat = sanitizeText(category, 80) || 'General';
    const cleanQ = sanitizeText(question, 300);
    const cleanA = sanitizeText(answer, 2000);
    if (cleanQ.length < 3 || cleanA.length < 3) throw new Error('INVALID_FAQ_CONTENT');

    const now = this.clock();
    const faqId = id || `faq_${now}_${Math.random().toString(36).slice(2, 7)}`;
    const faq = {
      id: faqId,
      category: cleanCat,
      question: cleanQ,
      answer: cleanA,
      published: Boolean(published),
      orderIndex: Number(orderIndex) || 0,
      updatedAtMillis: now
    };
    await this.store.saveFaq(faqId, faq);
    if (this.ownerService) {
      await this.ownerService.writeAuditLog({
        actorUid: ownerUid,
        action: id ? 'FAQ_UPDATED' : 'FAQ_CREATED',
        targetId: faqId,
        reason: cleanQ.slice(0, 80),
        previousValue: null,
        newValue: { published: faq.published, orderIndex: faq.orderIndex }
      });
    }
    return faq;
  }

  async deleteFaq({ ownerUid, faqId }) {
    if (!faqId) throw new Error('INVALID_FAQ_ID');
    await this.store.deleteFaq(faqId);
    if (this.ownerService) {
      await this.ownerService.writeAuditLog({
        actorUid: ownerUid,
        action: 'FAQ_DELETED',
        targetId: faqId,
        reason: 'Owner deleted FAQ',
        previousValue: null,
        newValue: null
      });
    }
    return { deleted: true, faqId };
  }

  stripPrivateFields(ticket) {
    const { internalNote, privateNote, ...publicFields } = ticket;
    return publicFields;
  }
}
