import { FieldValue, Timestamp } from 'firebase-admin/firestore';
import { NextResponse } from 'next/server';
import { getAdminDb, verifyAdminRequest } from '@/lib/firebase-admin';
import {
  computeStackedExpiryMs,
  isValidPaymentMethod,
  normalizeTrxId,
  resolveAuthoritativePackage,
  validatePaymentActionBody,
} from '@/lib/payment-validation';

export const runtime = 'nodejs';
export const dynamic = 'force-dynamic';

export async function POST(request: Request) {
  const verified = await verifyAdminRequest(request);
  if (!verified.ok) {
    return NextResponse.json({ error: verified.error }, { status: verified.status });
  }

  let body: unknown;
  try {
    body = await request.json();
  } catch {
    return NextResponse.json({ error: 'Malformed JSON body.' }, { status: 400 });
  }

  const parsed = validatePaymentActionBody(body);
  if (!parsed.ok) {
    return NextResponse.json({ error: parsed.error }, { status: 400 });
  }
  const { requestId, adminNote } = parsed.data;

  const db = getAdminDb();
  const reqRef = db.collection('payment_requests').doc(requestId);
  const packagesRef = db.collection('config').doc('packages');

  try {
    const result = await db.runTransaction(async (tx) => {
      const reqSnap = await tx.get(reqRef);
      if (!reqSnap.exists) {
        return { ok: false as const, status: 404, error: 'Payment request not found.' };
      }
      const reqData = reqSnap.data() || {};
      if (reqData.status !== 'pending') {
        return {
          ok: false as const,
          status: 409,
          error: `Request already ${String(reqData.status || 'processed')} — duplicate approval prevented.`,
        };
      }

      const userId = String(reqData.userId || '').trim();
      const packageId = String(reqData.packageId || '').trim();
      const method = reqData.method;
      const trxId = normalizeTrxId(reqData.transactionId);

      if (!userId || !packageId || !isValidPaymentMethod(method) || trxId.length < 6) {
        return { ok: false as const, status: 400, error: 'Payment request is missing required verification fields.' };
      }

      // Duplicate TrxID protection: ensure this exact (method, transactionId) was never already approved
      const dupSnap = await tx.get(
        db.collection('payment_requests')
          .where('method', '==', method)
          .where('transactionId', '==', trxId)
          .where('status', '==', 'approved')
          .limit(1),
      );
      if (!dupSnap.empty) {
        return {
          ok: false as const,
          status: 409,
          error: `Transaction ID ${trxId} (${method}) was already approved on another request.`,
        };
      }

      // Authoritative package lookup (never trust client-tampered durationDays or benefits)
      const pkgDoc = await tx.get(packagesRef);
      const pkg = resolveAuthoritativePackage(packageId, pkgDoc.exists ? pkgDoc.data()?.items : null);
      if (!pkg) {
        return { ok: false as const, status: 400, error: `Package "${packageId}" not found in server configuration.` };
      }

      const entRef = db.collection('user_entitlements').doc(userId);
      const entSnap = await tx.get(entRef);
      const existing = entSnap.exists ? entSnap.data() || {} : {};
      const existingActive = existing.active === true;
      const existingExpiresAtMs =
        typeof existing.expiresAt?.toMillis === 'function' ? existing.expiresAt.toMillis() : 0;

      const nowMs = Date.now();
      const { baseMs, expiresAtMs } = computeStackedExpiryMs(
        nowMs,
        existingActive,
        existingExpiresAtMs,
        pkg.durationDays,
      );

      const startedTs = existingActive && existingExpiresAtMs > nowMs && existing.startedAt
        ? existing.startedAt
        : Timestamp.fromMillis(nowMs);
      const expiresTs = Timestamp.fromMillis(expiresAtMs);

      tx.update(reqRef, {
        status: 'approved',
        adminNote: adminNote || 'Verified and approved.',
        reviewedByUid: verified.admin.uid,
        reviewedByEmail: verified.admin.email,
        reviewedAt: FieldValue.serverTimestamp(),
        activatedExpiresAt: expiresTs,
        durationDays: pkg.durationDays,
        amountBdt: pkg.priceBdt,
        packageName: pkg.name,
      });

      tx.set(entRef, {
        userId,
        active: true,
        packageId: pkg.id,
        packageName: pkg.name,
        removeAds: pkg.removeAds,
        unlockMultiDest: pkg.unlockMultiDest,
        unlockProThemes: pkg.unlockProThemes,
        prioritySupport: pkg.prioritySupport,
        durationDays: pkg.durationDays,
        startedAt: startedTs,
        expiresAt: expiresTs,
        lastRequestId: requestId,
        stackedFromMs: baseMs,
        updatedAt: FieldValue.serverTimestamp(),
      });

      const logRef = db.collection('admin_logs').doc();
      tx.set(logRef, {
        adminUid: verified.admin.uid,
        adminEmail: verified.admin.email,
        action: 'payment_approve',
        target: `payment_requests/${requestId}`,
        summary: `Approved ${method.toUpperCase()} ${trxId} for ${pkg.name} (${pkg.durationDays}d) → expires ${new Date(expiresAtMs).toISOString()}`.slice(0, 500),
        createdAt: FieldValue.serverTimestamp(),
      });

      return {
        ok: true as const,
        requestId,
        userId,
        packageName: pkg.name,
        durationDays: pkg.durationDays,
        expiresAtMs,
      };
    });

    if (!result.ok) {
      return NextResponse.json({ error: result.error }, { status: result.status });
    }
    return NextResponse.json(result, { status: 200, headers: { 'Cache-Control': 'no-store' } });
  } catch (err) {
    console.error('Payment approve transaction failed:', err);
    return NextResponse.json({ error: 'Transaction failed while approving payment.' }, { status: 500 });
  }
}
