import test from 'node:test';
import assert from 'node:assert/strict';
import { SupportService } from '../support/supportService.mjs';
import { OwnerService } from '../owner-security/ownerService.mjs';

function createInMemorySupportAndOwnerStore() {
  const tickets = new Map();
  const messages = [];
  const internalNotes = new Map();
  const faqs = new Map();
  const auditLogs = [];
  let supportConfig = {
    whatsappNumber: '919876543210',
    supportPhoneNumber: '+919876543210',
    defaultWhatsappMessage: 'Need help with FASTORDER PRO'
  };

  const ownerStore = {
    async appendAuditLog(entry) { auditLogs.push(entry); }
  };

  const supportStore = {
    async getSupportConfig() { return supportConfig; },
    async saveSupportConfig(next) { supportConfig = next; },
    async findTicketByClientRequestId(captainId, reqId) {
      return [...tickets.values()].find((t) => t.captainId === captainId && t.clientRequestId === reqId) ?? null;
    },
    async saveTicket(id, data) { tickets.set(id, { ...data }); },
    async getTicket(id) { return tickets.get(id) ?? null; },
    async updateTicket(id, patch) { tickets.set(id, { ...tickets.get(id), ...patch }); },
    async listTicketsByCaptain(captainId) {
      return [...tickets.values()].filter((t) => t.captainId === captainId);
    },
    async listAllTickets() { return [...tickets.values()]; },
    async addMessage(msg) { messages.push(msg); },
    async listMessagesForTicket(ticketId) { return messages.filter((m) => m.ticketId === ticketId); },
    async saveInternalNote(ticketId, data) { internalNotes.set(ticketId, data); },
    async getInternalNote(ticketId) { return internalNotes.get(ticketId) ?? null; },
    async listFaqs() { return [...faqs.values()]; },
    async saveFaq(id, data) { faqs.set(id, data); },
    async deleteFaq(id) { faqs.delete(id); }
  };

  const ownerService = new OwnerService(ownerStore, () => 1_700_000_000_000);
  const supportService = new SupportService(supportStore, ownerService, () => 1_700_000_000_000);
  return { supportService, auditLogs };
}

test('captain ticket creation is idempotent on retry and blocks cross-captain access', async () => {
  const { supportService } = createInMemorySupportAndOwnerStore();

  const first = await supportService.createTicket({
    captainId: 'cap-1',
    category: 'Order Detection',
    subject: 'Rapido notification missed',
    description: 'Order alert did not trigger detection.',
    clientRequestId: 'req-123'
  });
  assert.equal(first.duplicate, false);

  const retry = await supportService.createTicket({
    captainId: 'cap-1',
    category: 'Order Detection',
    subject: 'Rapido notification missed',
    description: 'Order alert did not trigger detection.',
    clientRequestId: 'req-123'
  });
  assert.equal(retry.duplicate, true);
  assert.equal(retry.ticket.id, first.ticket.id);

  // Another captain cannot read or reply or close cap-1's ticket
  await assert.rejects(
    () => supportService.getCaptainTicketDetail({ captainId: 'cap-2', ticketId: first.ticket.id }),
    /FORBIDDEN_TICKET_ACCESS/
  );
  await assert.rejects(
    () => supportService.replyAsCaptain({ captainId: 'cap-2', ticketId: first.ticket.id, message: 'Hi' }),
    /FORBIDDEN_TICKET_ACCESS/
  );
  await assert.rejects(
    () => supportService.closeTicketAsCaptain({ captainId: 'cap-2', ticketId: first.ticket.id }),
    /FORBIDDEN_TICKET_ACCESS/
  );
});

test('owner replies with internal notes hidden from captains and writes audit log', async () => {
  const { supportService, auditLogs } = createInMemorySupportAndOwnerStore();

  const { ticket } = await supportService.createTicket({
    captainId: 'cap-1',
    category: 'Membership and Payment',
    subject: 'Payment pending',
    description: 'Paid via UPI, checking status.'
  });

  await supportService.replyAsOwner({
    ownerUid: 'owner-1',
    ticketId: ticket.id,
    replyMessage: 'We verified your order and activated your plan.',
    status: 'RESOLVED',
    internalNote: 'PRIVATE: Verified Razorpay webhook log.'
  });

  const captainView = await supportService.getCaptainTicketDetail({
    captainId: 'cap-1',
    ticketId: ticket.id
  });
  assert.equal(captainView.ticket.status, 'RESOLVED');
  assert.equal(captainView.ticket.internalNote, undefined);
  assert.equal(captainView.messages.length, 2);

  const ownerView = await supportService.listAllTicketsForOwner({});
  assert.equal(ownerView[0].internalNote, 'PRIVATE: Verified Razorpay webhook log.');
  assert.equal(auditLogs.some((l) => l.action === 'OWNER_SUPPORT_REPLY'), true);
});

test('FAQs respect published visibility and input validation', async () => {
  const { supportService, auditLogs } = createInMemorySupportAndOwnerStore();

  await assert.rejects(
    () => supportService.createTicket({
      captainId: 'cap-1',
      category: 'InvalidCat',
      subject: 'Hi',
      description: 'Short'
    }),
    /INVALID_CATEGORY/
  );

  await supportService.saveFaq({
    ownerUid: 'owner-1',
    category: 'Permissions',
    question: 'Why is Accessibility required?',
    answer: 'To observe supported driver app order screens locally.',
    published: true,
    orderIndex: 1
  });
  await supportService.saveFaq({
    ownerUid: 'owner-1',
    category: 'Internal',
    question: 'Draft FAQ',
    answer: 'Unpublished draft answer.',
    published: false,
    orderIndex: 2
  });

  const captainFaqs = await supportService.listPublishedFaqs();
  assert.equal(captainFaqs.length, 1);
  assert.equal(captainFaqs[0].question, 'Why is Accessibility required?');

  const ownerFaqs = await supportService.listAllFaqsForOwner();
  assert.equal(ownerFaqs.length, 2);
  assert.equal(auditLogs.filter((l) => l.action === 'FAQ_CREATED').length, 2);
});
