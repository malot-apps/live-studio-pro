import { FieldValue } from 'firebase-admin/firestore';
import { NextResponse } from 'next/server';
import type { Message } from 'firebase-admin/messaging';
import { validateFcmPayload } from '@/lib/fcm-validation';
import { getAdminDb, getAdminMessaging, verifyAdminRequest } from '@/lib/firebase-admin';

export const runtime = 'nodejs';
export const dynamic = 'force-dynamic';

export async function POST(request: Request) {
  const verified = await verifyAdminRequest(request);
  if (!verified.ok) {
    return NextResponse.json({ error: verified.error }, { status: verified.status });
  }

  const contentType = request.headers.get('content-type') || '';
  if (!contentType.toLowerCase().includes('application/json')) {
    return NextResponse.json({ error: 'Expected application/json request body.' }, { status: 415 });
  }

  let rawBody: unknown;
  try {
    const rawText = await request.text();
    if (rawText.length > 16_384) {
      return NextResponse.json({ error: 'Request payload is too large.' }, { status: 413 });
    }
    rawBody = JSON.parse(rawText);
  } catch {
    return NextResponse.json({ error: 'Malformed JSON body.' }, { status: 400 });
  }

  const parsed = validateFcmPayload(rawBody);
  if (!parsed.ok) {
    return NextResponse.json({ error: parsed.error }, { status: 400 });
  }
  const payload = parsed.data;
  const channelId = payload.type === 'maintenance' ? 'studio_maintenance' : 'studio_announcements';
  const displayBody =
    payload.type === 'maintenance' && payload.eta && !payload.body.toLowerCase().includes(payload.eta.toLowerCase())
      ? `${payload.body} (ETA: ${payload.eta})`.slice(0, 500)
      : payload.body;

  const fcmMessage: Message = {
    topic: payload.topic,
    notification: {
      title: payload.title,
      body: displayBody,
    },
    data: {
      type: payload.type,
      title: payload.title,
      body: payload.body,
      eta: payload.eta,
      actionUrl: payload.actionUrl,
      priority: payload.priority,
    },
    android: {
      priority: payload.priority === 'high' ? 'high' : 'normal',
      notification: {
        channelId,
        priority: payload.priority === 'high' ? 'high' : 'default',
        defaultSound: true,
      },
    },
  };

  let fcmMessageId = '';
  try {
    fcmMessageId = await getAdminMessaging().send(fcmMessage, payload.dryRun);
  } catch (err) {
    const code = (err as { code?: string })?.code || 'messaging/error';
    const message =
      code === 'messaging/third-party-auth-error' || code === 'messaging/authentication-error'
        ? 'Firebase Cloud Messaging rejected the server credentials. Verify the service account has Firebase Cloud Messaging Admin permissions.'
        : 'Failed to dispatch message through Firebase Cloud Messaging. Ensure Cloud Messaging API (V1) is enabled in Firebase Console.';
    return NextResponse.json({ error: message, code }, { status: 502 });
  }

  try {
    const db = getAdminDb();
    const recordRef = db.collection('push_notifications').doc();
    await recordRef.set({
      type: payload.type,
      topic: payload.topic,
      title: payload.title,
      body: payload.body,
      eta: payload.eta,
      actionUrl: payload.actionUrl,
      priority: payload.priority,
      dryRun: payload.dryRun,
      fcmMessageId,
      sentByUid: verified.admin.uid,
      sentByEmail: verified.admin.email,
      status: payload.dryRun ? 'dry_run' : 'sent',
      createdAt: FieldValue.serverTimestamp(),
    });

    if (payload.alsoUpdateBanner && !payload.dryRun) {
      if (payload.type === 'maintenance') {
        await db.collection('config').doc('maintenance').set({
          enabled: true,
          title: payload.title.slice(0, 120),
          message: payload.body.slice(0, 1000),
          eta: payload.eta.slice(0, 120),
          updatedBy: verified.admin.uid,
          updatedAt: FieldValue.serverTimestamp(),
        });
      } else {
        await db.collection('config').doc('announcements').set({
          enabled: true,
          title: payload.title.slice(0, 140),
          body: payload.body.slice(0, 1000),
          actionLabel: payload.actionUrl ? 'Open Link' : '',
          actionUrl: payload.actionUrl.slice(0, 400),
          level: payload.priority === 'high' ? 'warning' : 'info',
          updatedBy: verified.admin.uid,
          updatedAt: FieldValue.serverTimestamp(),
        });
      }
    }

    await db.collection('admin_logs').add({
      adminUid: verified.admin.uid,
      adminEmail: verified.admin.email,
      action: payload.dryRun ? 'fcm_dry_run' : `fcm_send_${payload.type}`,
      target: `topics/${payload.topic}`,
      summary: `${payload.dryRun ? '[DRY RUN] ' : ''}Sent "${payload.title}" to ${payload.topic}${payload.alsoUpdateBanner && !payload.dryRun ? ' (+ updated in-app banner)' : ''}`.slice(0, 500),
      createdAt: FieldValue.serverTimestamp(),
    });

    return NextResponse.json(
      {
        ok: true,
        id: recordRef.id,
        fcmMessageId,
        dryRun: payload.dryRun,
        topic: payload.topic,
        bannerUpdated: payload.alsoUpdateBanner && !payload.dryRun,
      },
      { status: 200, headers: { 'Cache-Control': 'no-store' } },
    );
  } catch {
    return NextResponse.json(
      {
        ok: true,
        fcmMessageId,
        dryRun: payload.dryRun,
        warning: 'Push notification dispatched to FCM, but logging history to Firestore failed.',
      },
      { status: 200, headers: { 'Cache-Control': 'no-store' } },
    );
  }
}
