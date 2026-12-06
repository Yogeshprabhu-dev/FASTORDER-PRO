/**
 * Trusted server-side Owner Admin Panel service.
 * Enforces single-owner authorization, re-authentication recency checks,
 * and immutable audit logging for every privileged action.
 */
export class OwnerService {
  constructor(store, clock = () => Date.now()) {
    this.store = store;
    this.clock = clock;
  }

  async verifyOwnerIdentity({ uid, deviceId = null, authTimeSeconds = null, requireFreshAuth = false }) {
    if (!uid) throw new Error('UNAUTHENTICATED');
    const ownerDoc = await this.store.getOwnerAccount(uid);
    if (!ownerDoc || ownerDoc.active !== true || ownerDoc.role !== 'owner') {
      throw new Error('OWNER_ACCESS_DENIED');
    }
    const allowlist = Array.isArray(ownerDoc.allowedDeviceIds) ? ownerDoc.allowedDeviceIds : [];
    if (allowlist.length > 0 && (!deviceId || !allowlist.includes(deviceId))) {
      throw new Error('OWNER_DEVICE_NOT_ALLOWED');
    }
    if (requireFreshAuth) {
      const nowSec = Math.floor(this.clock() / 1000);
      if (!authTimeSeconds || (nowSec - authTimeSeconds) > MAX_REAUTH_AGE_SECONDS) {
        throw new Error('OWNER_REAUTH_REQUIRED');
      }
    }
    return ownerDoc;
  }

  async provisionSingleOwner({ uid, email, allowedDeviceIds = [] }) {
    if (!uid || !email) throw new Error('INVALID_OWNER_PROVISION_INPUT');
    const existingOwners = await this.store.listOwnerAccounts();
    if (existingOwners.some((o) => o.active === true)) {
      throw new Error('OWNER_ALREADY_EXISTS');
    }
    const now = this.clock();
    const record = {
      uid,
      email: email.trim(),
      role: 'owner',
      active: true,
      allowedDeviceIds,
      createdAtMillis: now
    };
    await this.store.saveOwnerAccount(uid, record);
    await this.writeAuditLog({
      actorUid: uid,
      action: 'OWNER_PROVISIONED',
      targetId: uid,
      reason: 'Initial single owner provisioning',
      previousValue: null,
      newValue: { email: record.email, role: 'owner' }
    });
    return record;
  }

  async getDashboardStats() {
    const now = this.clock();
    const dayAgo = now - 24 * 60 * 60 * 1000;
    const weekAgo = now - 7 * 24 * 60 * 60 * 1000;
    const monthAgo = now - 30 * 24 * 60 * 60 * 1000;

    const [captains, payments, tickets] = await Promise.all([
      this.store.listCaptains(),
      this.store.listPayments(),
      this.store.listSupportTickets()
    ]);

    const activeCaptains = captains.filter((c) => c.accountStatus === 'ACTIVE').length;
    const blockedCaptains = captains.filter((c) => c.accountStatus === 'BLOCKED').length;
    const activeMemberships = captains.filter(
      (c) => c.membershipStatus === 'ACTIVE' && (c.membershipExpiryMillis ?? 0) > now
    ).length;
    const expiredMemberships = captains.filter(
      (c) => c.membershipStatus === 'EXPIRED' ||
        (c.membershipStatus === 'ACTIVE' && (c.membershipExpiryMillis ?? 0) <= now)
    ).length;
    const newRegistrations = captains.filter((c) => (c.createdAtMillis ?? 0) >= weekAgo).length;

    const captured = payments.filter((p) => p.status === 'CAPTURED_VERIFIED' && !p.complimentary);
    const dailyRevenueInr = captured.filter((p) => (p.createdAtMillis ?? 0) >= dayAgo).reduce((s, p) => s + (p.amountInr ?? 0), 0);
    const weeklyRevenueInr = captured.filter((p) => (p.createdAtMillis ?? 0) >= weekAgo).reduce((s, p) => s + (p.amountInr ?? 0), 0);
    const monthlyRevenueInr = captured.filter((p) => (p.createdAtMillis ?? 0) >= monthAgo).reduce((s, p) => s + (p.amountInr ?? 0), 0);

    return {
      totalCaptains: captains.length,
      activeCaptains,
      blockedCaptains,
      activeMemberships,
      expiredMemberships,
      newRegistrations,
      dailyRevenueInr,
      weeklyRevenueInr,
      monthlyRevenueInr,
      successfulPayments: captured.length,
      failedPayments: payments.filter((p) => p.status === 'FAILED').length,
      refunds: payments.filter((p) => p.status === 'REFUNDED').length,
      openSupportTickets: tickets.filter((t) => t.status === 'OPEN' || t.status === 'IN_PROGRESS').length
    };
  }

  async searchCaptains(query = '') {
    const q = query.trim().toLowerCase();
    const captains = await this.store.listCaptains();
    if (!q) return captains.slice(0, 100);
    return captains.filter((c) =>
      (c.uid ?? '').toLowerCase().includes(q) ||
      (c.email ?? '').toLowerCase().includes(q) ||
      (c.displayName ?? '').toLowerCase().includes(q) ||
      (c.phone ?? '').toLowerCase().includes(q)
    );
  }

  async setCaptainAccountStatus({ ownerUid, captainId, accountStatus, reason }) {
    if (!['ACTIVE', 'BLOCKED'].includes(accountStatus)) throw new Error('INVALID_ACCOUNT_STATUS');
    if (!reason || !reason.trim()) throw new Error('REASON_REQUIRED');

    const captain = await this.store.getCaptain(captainId);
    if (!captain) throw new Error('CAPTAIN_NOT_FOUND');

    const prevStatus = captain.accountStatus ?? 'ACTIVE';
    await this.store.updateCaptain(captainId, {
      accountStatus,
      updatedAtMillis: this.clock()
    });
    await this.writeAuditLog({
      actorUid: ownerUid,
      action: accountStatus === 'BLOCKED' ? 'CAPTAIN_BLOCKED' : 'CAPTAIN_UNBLOCKED',
      targetId: captainId,
      reason: reason.trim(),
      previousValue: { accountStatus: prevStatus },
      newValue: { accountStatus }
    });
    return { captainId, accountStatus };
  }

  async manageCaptainMembership({
    ownerUid,
    captainId,
    operation,
    durationHours = 24,
    planId = 'custom',
    reason,
    internalNote = ''
  }) {
    if (!reason || !reason.trim()) throw new Error('REASON_REQUIRED');
    const captain = await this.store.getCaptain(captainId);
    if (!captain) throw new Error('CAPTAIN_NOT_FOUND');

    const now = this.clock();
    const prev = {
      membershipStatus: captain.membershipStatus ?? 'NONE',
      activePlanId: captain.activePlanId ?? null,
      membershipExpiryMillis: captain.membershipExpiryMillis ?? null,
      complimentary: Boolean(captain.complimentary)
    };

    let next;
    switch (operation) {
      case 'ACTIVATE':
      case 'EXTEND':
      case 'GRANT_COMPLIMENTARY': {
        if (durationHours <= 0) throw new Error('INVALID_DURATION');
        const isComplimentary = operation === 'GRANT_COMPLIMENTARY';
        const base = operation === 'EXTEND' ? Math.max(captain.membershipExpiryMillis ?? 0, now) : now;
        const expiry = base + durationHours * 60 * 60 * 1000;
        const subId = `owner_${operation.toLowerCase()}_${captainId}_${now}`;

        // Separate complimentary/owner subscription record; NEVER forge a paid payment record
        await this.store.saveSubscription(subId, {
          id: subId,
          captainId,
          orderId: null,
          paymentId: null,
          planId: isComplimentary ? 'complimentary' : planId,
          planSnapshot: { name: isComplimentary ? 'Complimentary' : planId, priceInr: 0, durationHours },
          complimentary: isComplimentary,
          grantedByOwnerId: ownerUid,
          reason: reason.trim(),
          internalNote: internalNote.trim(),
          activatedAtMillis: now,
          expiresAtMillis: expiry,
          status: 'ACTIVE'
        });

        next = {
          membershipStatus: 'ACTIVE',
          activePlanId: isComplimentary ? 'complimentary' : planId,
          membershipActivatedAtMillis: now,
          membershipExpiryMillis: expiry,
          complimentary: isComplimentary,
          ownerNote: internalNote.trim()
        };
        break;
      }
      case 'DEACTIVATE': {
        next = {
          membershipStatus: 'EXPIRED',
          membershipExpiryMillis: now,
          ownerNote: internalNote.trim()
        };
        break;
      }
      default:
        throw new Error('INVALID_MEMBERSHIP_OPERATION');
    }

    await this.store.updateCaptain(captainId, next);
    await this.writeAuditLog({
      actorUid: ownerUid,
      action: `MEMBERSHIP_${operation}`,
      targetId: captainId,
      reason: reason.trim(),
      previousValue: prev,
      newValue: next
    });
    return { captainId, ...next };
  }

  async savePlan({ ownerUid, planId, name, priceInr, durationHours, enabled = true, promotional = false, reason }) {
    if (!planId || !name || priceInr <= 0 || durationHours <= 0) throw new Error('INVALID_PLAN_FIELDS');
    if (!reason || !reason.trim()) throw new Error('REASON_REQUIRED');

    const prev = await this.store.getPlan(planId);
    const next = {
      id: planId.toLowerCase(),
      name: name.trim(),
      priceInr,
      amountPaise: Math.round(priceInr * 100),
      durationHours,
      enabled: Boolean(enabled),
      promotional: Boolean(promotional),
      updatedAtMillis: this.clock()
    };
    await this.store.savePlan(next.id, next);
    await this.writeAuditLog({
      actorUid: ownerUid,
      action: prev ? 'PLAN_UPDATED' : 'PLAN_CREATED',
      targetId: next.id,
      reason: reason.trim(),
      previousValue: prev,
      newValue: next
    });
    return next;
  }

  async searchPayments({ query = '', status = '' }) {
    const q = query.trim().toLowerCase();
    const st = status.trim().toUpperCase();
    const payments = await this.store.listPayments();
    return payments.filter((p) => {
      const matchesStatus = !st || (p.status ?? '').toUpperCase() === st;
      const matchesQuery =
        !q ||
        (p.orderId ?? '').toLowerCase().includes(q) ||
        (p.paymentId ?? '').toLowerCase().includes(q) ||
        (p.captainId ?? '').toLowerCase().includes(q);
      return matchesStatus && matchesQuery;
    });
  }

  async replySupportTicket({ ownerUid, ticketId, replyMessage, status, privateNote = '' }) {
    if (!ticketId || !replyMessage?.trim()) throw new Error('INVALID_TICKET_REPLY');
    const ticket = await this.store.getSupportTicket(ticketId);
    if (!ticket) throw new Error('TICKET_NOT_FOUND');

    const now = this.clock();
    const nextStatus = status || ticket.status || 'IN_PROGRESS';
    await this.store.updateSupportTicket(ticketId, {
      status: nextStatus,
      privateNote: privateNote.trim(),
      updatedAtMillis: now
    });
    await this.store.addSupportMessage({
      ticketId,
      captainId: ticket.captainId,
      senderRole: 'owner',
      senderUid: ownerUid,
      message: replyMessage.trim(),
      createdAtMillis: now
    });
    await this.writeAuditLog({
      actorUid: ownerUid,
      action: 'SUPPORT_TICKET_UPDATED',
      targetId: ticketId,
      reason: `Status -> ${nextStatus}`,
      previousValue: { status: ticket.status },
      newValue: { status: nextStatus }
    });
    return { ticketId, status: nextStatus };
  }

  async updatePlatformSettings({ ownerUid, settings, reason }) {
    if (!reason || !reason.trim()) throw new Error('REASON_REQUIRED');
    const prev = await this.store.getPlatformSettings();
    const next = { ...settings, updatedAtMillis: this.clock() };
    await this.store.savePlatformSettings(next);
    await this.writeAuditLog({
      actorUid: ownerUid,
      action: 'PLATFORM_SETTINGS_UPDATED',
      targetId: 'global',
      reason: reason.trim(),
      previousValue: prev,
      newValue: next
    });
    return next;
  }

  async publishAnnouncement({ ownerUid, title, body, active = true }) {
    if (!title?.trim() || !body?.trim()) throw new Error('INVALID_ANNOUNCEMENT');
    const id = `ann_${this.clock()}`;
    const item = { id, title: title.trim(), body: body.trim(), active: Boolean(active), createdAtMillis: this.clock() };
    await this.store.saveAnnouncement(id, item);
    await this.writeAuditLog({
      actorUid: ownerUid,
      action: 'ANNOUNCEMENT_PUBLISHED',
      targetId: id,
      reason: title.trim(),
      previousValue: null,
      newValue: item
    });
    return item;
  }

  async listAuditLogs(limit = 100) {
    return this.store.listAuditLogs(limit);
  }

  async writeAuditLog({ actorUid, action, targetId, reason, previousValue, newValue }) {
    await this.store.appendAuditLog({
      id: `log_${this.clock()}_${Math.random().toString(36).slice(2, 8)}`,
      actorUid,
      action,
      targetId,
      reason,
      previousValue,
      newValue,
      timestampMillis: this.clock()
    });
  }
}

export const MAX_REAUTH_AGE_SECONDS = 900; // 15 minutes
