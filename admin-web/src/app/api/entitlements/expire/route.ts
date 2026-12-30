import { FieldValue, Timestamp } from 'firebase-admin/firestore';
import { NextResponse } from 'next/server';
import { getAdminDb, verifyAdminRequest } from '@/lib/firebase-admin';

export const runtime = 'nodejs';
export const dynamic = 'force-dynamic';

/**
 * Server-side expiry sweep: finds active user_entitlements whose expiresAt <= now
 * and disables all premium flags atomically, restoring ads and free-tier limits.
 */
export async function POST(request: Request) {
  const verified = await verifyAdminRequest(request);
  if (!verified.ok) {
    return NextResponse.json({ error: verified.error }, { status: verified.status });
  }

  const db = getAdminDb();
  const nowTs = Timestamp.now();

  try {
    const snap = await db
      .collection('user_entitlements')
      .where('active', '==', true)
      .where('expiresAt', '<=', nowTs)
      .limit(200)
      .get();

    if (snap.empty) {
      return NextResponse.json({ ok: true, expiredCount: 0 }, { status: 200 });
    }

    const batch = db.batch();
    snap.docs.forEach((doc) => {
      batch.update(doc.ref, {
        active: false,
        removeAds: false,
        unlockMultiDest: false,
        unlockProThemes: false,
        prioritySupport: false,
        expiredAt: FieldValue.serverTimestamp(),
        updatedAt: FieldValue.serverTimestamp(),
      });
    });
    const logRef = db.collection('admin_logs').doc();
    batch.set(logRef, {
      adminUid: verified.admin.uid,
      adminEmail: verified.admin.email,
      action: 'entitlements_expire_sweep',
      target: 'user_entitlements',
      summary: `Expired ${snap.size} entitlement(s) and restored free-tier limits.`,
      createdAt: FieldValue.serverTimestamp(),
    });
    await batch.commit();

    return NextResponse.json(
      { ok: true, expiredCount: snap.size },
      { status: 200, headers: { 'Cache-Control': 'no-store' } },
    );
  } catch (err) {
    console.error('Expiry sweep failed:', err);
    return NextResponse.json({ error: 'Expiry sweep failed.' }, { status: 500 });
  }
}
