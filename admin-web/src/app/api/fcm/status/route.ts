import { NextResponse } from 'next/server';
import { FCM_TOPICS } from '@/lib/fcm-validation';
import { getConfiguredProjectId, isAdminSdkConfigured, verifyAdminRequest } from '@/lib/firebase-admin';

export const runtime = 'nodejs';
export const dynamic = 'force-dynamic';

export async function GET(request: Request) {
  if (!isAdminSdkConfigured()) {
    // Still require a Bearer token presence before returning setup status.
    const authHeader = request.headers.get('authorization') || '';
    if (!authHeader.startsWith('Bearer ')) {
      return NextResponse.json({ error: 'Authentication required.' }, { status: 401 });
    }
    return NextResponse.json(
      {
        configured: false,
        projectId: null,
        topics: FCM_TOPICS,
        message: 'Server Firebase Admin credentials are not configured yet.',
      },
      { status: 200, headers: { 'Cache-Control': 'no-store' } },
    );
  }

  const verified = await verifyAdminRequest(request);
  if (!verified.ok) {
    return NextResponse.json({ error: verified.error }, { status: verified.status });
  }

  return NextResponse.json(
    {
      configured: true,
      projectId: getConfiguredProjectId(),
      topics: FCM_TOPICS,
      message: 'FCM HTTP v1 server dispatch is ready.',
    },
    { status: 200, headers: { 'Cache-Control': 'no-store' } },
  );
}
