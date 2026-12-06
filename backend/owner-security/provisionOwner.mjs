import admin from 'firebase-admin';
import { OwnerService } from './ownerService.mjs';

/**
 * Out-of-band CLI provisioning script for the single FASTORDER PRO owner account.
 * Usage:
 *   $env:GOOGLE_APPLICATION_CREDENTIALS="C:\path\to\serviceAccount.json"
 *   node owner-security/provisionOwner.mjs <owner_firebase_uid> <owner_email> [device_id]
 */
const [, , uid, email, deviceId] = process.argv;

if (!uid || !email) {
  console.error('Usage: node owner-security/provisionOwner.mjs <uid> <email> [deviceId]');
  process.exit(1);
}

if (!admin.apps.length) {
  admin.initializeApp();
}

const db = admin.firestore();
const store = {
  async getOwnerAccount(id) {
    const snap = await db.collection('owner_accounts').doc(id).get();
    return snap.exists ? snap.data() : null;
  },
  async listOwnerAccounts() {
    const snap = await db.collection('owner_accounts').get();
    return snap.docs.map((d) => d.data());
  },
  async saveOwnerAccount(id, data) {
    await db.collection('owner_accounts').doc(id).set(data);
  },
  async appendAuditLog(entry) {
    await db.collection('audit_logs').doc(entry.id).set(entry);
  }
};

const ownerService = new OwnerService(store);
try {
  const result = await ownerService.provisionSingleOwner({
    uid,
    email,
    allowedDeviceIds: deviceId ? [deviceId] : []
  });
  console.log('Provisioned single owner account:', result.uid);
} catch (err) {
  console.error('Failed to provision owner:', err.message);
  process.exit(2);
}
