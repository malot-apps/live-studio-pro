import { FieldValue } from 'firebase-admin/firestore';
import { NextResponse } from 'next/server';
import { getAdminDb, verifyAdminRequest } from '@/lib/firebase-admin';
import { validatePaymentActionBody } from '@/lib/payment-validation';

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

  try {
    const result = await db.runTransaction(async (tx) => {
      const snap = await tx.get(reqRef);
      if (!snap.exists) {
        return { ok: false as const, status: 404, error: 'Payment request not found.' };
      }
      const data = snap.data() || {};
      if (data.status !== 'pending') {
        return { ok: false as const, status: 409, error: `Request is already ${String(data.status)}.` };
      }
      tx.update(reqRef, {
        status: 'rejected',
        adminNote: adminNote || 'Payment could not be verified.',
        reviewedByUid: verified.admin.uid,
        reviewedByEmail: verified.admin.email,
        reviewedAt: FieldValue.serverTimestamp(),
      });
      const logRef = db.collection('admin_logs').doc();
      tx.set(logRef, {
        adminUid: verified.admin.uid,
        adminEmail: verified.admin.email,
        action: 'payment_reject',
        target: `payment_requests/${requestId}`,
        summary: `Rejected ${String(data.method || '').toUpperCase()} ${String(data.transactionId || '')}${adminNote ? `: ${adminNote}` : ''}`.slice(0, 500),
        createdAt: FieldValue.serverTimestamp(),
      });
      return { ok: true as const, requestId };
    });

    if (!result.ok) {
      return NextResponse.json({ error: result.error }, { status: result.status });
    }
    return NextResponse.json(result, { status: 200, headers: { 'Cache-Control': 'no-store' } });
  } catch (err) {
    console.error('Payment reject transaction failed:', err);
    return NextResponse.json({ error: 'Failed to reject payment request.' }, { status: 500 });
  }
}
