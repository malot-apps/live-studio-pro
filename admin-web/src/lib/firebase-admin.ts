import { cert, getApps, initializeApp, type App, type ServiceAccount } from 'firebase-admin/app';
import { getAuth } from 'firebase-admin/auth';
import { getFirestore, type Firestore } from 'firebase-admin/firestore';
import { getMessaging, type Messaging } from 'firebase-admin/messaging';

const DEFAULT_DATABASE_ID =
  process.env.NEXT_PUBLIC_FIRESTORE_DATABASE_ID ||
  'ai-studio-android-livestud-1c4884ae-fb0e-4e7b-b35f-420a9881b11a';

const BOOTSTRAP_ADMIN_EMAIL = (
  process.env.ADMIN_BOOTSTRAP_EMAIL ||
  process.env.NEXT_PUBLIC_ADMIN_BOOTSTRAP_EMAIL ||
  'tonmoymirmoloy@gmail.com'
).toLowerCase();

interface ParsedServiceAccount {
  projectId: string;
  clientEmail: string;
  privateKey: string;
}

function readServiceAccountFromEnv(): ParsedServiceAccount | null {
  const rawJson = process.env.FIREBASE_SERVICE_ACCOUNT_JSON?.trim();
  if (rawJson) {
    try {
      const parsed = JSON.parse(rawJson) as Record<string, unknown>;
      const projectId = typeof parsed.project_id === 'string' ? parsed.project_id : '';
      const clientEmail = typeof parsed.client_email === 'string' ? parsed.client_email : '';
      const privateKey = typeof parsed.private_key === 'string'
        ? parsed.private_key.replace(/\\n/g, '\n')
        : '';
      if (projectId && clientEmail && privateKey) {
        return { projectId, clientEmail, privateKey };
      }
    } catch {
      return null;
    }
  }

  const projectId = process.env.FIREBASE_PROJECT_ID?.trim() || '';
  const clientEmail = process.env.FIREBASE_CLIENT_EMAIL?.trim() || '';
  const rawKey = process.env.FIREBASE_PRIVATE_KEY?.trim() || '';
  if (projectId && clientEmail && rawKey) {
    return {
      projectId,
      clientEmail,
      privateKey: rawKey.replace(/\\n/g, '\n'),
    };
  }
  return null;
}

export function isAdminSdkConfigured(): boolean {
  return readServiceAccountFromEnv() !== null;
}

export function getConfiguredProjectId(): string | null {
  return readServiceAccountFromEnv()?.projectId ?? null;
}

export function getAdminApp(): App {
  const existing = getApps().find((a) => a.name === 'fcm-admin');
  if (existing) return existing;

  const sa = readServiceAccountFromEnv();
  if (!sa) {
    throw new Error('Firebase Admin SDK credentials are not configured on the server.');
  }

  const serviceAccount: ServiceAccount = {
    projectId: sa.projectId,
    clientEmail: sa.clientEmail,
    privateKey: sa.privateKey,
  };

  return initializeApp(
    {
      credential: cert(serviceAccount),
      projectId: sa.projectId,
    },
    'fcm-admin',
  );
}

export function getAdminDb(): Firestore {
  return getFirestore(getAdminApp(), DEFAULT_DATABASE_ID);
}

export function getAdminMessaging(): Messaging {
  return getMessaging(getAdminApp());
}

export interface VerifiedAdminCaller {
  uid: string;
  email: string;
  role: 'super_admin' | 'editor';
}

export async function verifyAdminRequest(
  request: Request,
): Promise<{ ok: true; admin: VerifiedAdminCaller } | { ok: false; status: number; error: string }> {
  if (!isAdminSdkConfigured()) {
    return {
      ok: false,
      status: 503,
      error: 'FCM server credentials are not configured. Set FIREBASE_SERVICE_ACCOUNT_JSON (or split FIREBASE_* variables) in server environment settings.',
    };
  }

  const authHeader = request.headers.get('authorization') || '';
  if (!authHeader.startsWith('Bearer ')) {
    return { ok: false, status: 401, error: 'Missing Authorization Bearer token.' };
  }
  const idToken = authHeader.slice(7).trim();
  if (!idToken || idToken.length > 4096) {
    return { ok: false, status: 401, error: 'Invalid Authorization token.' };
  }

  try {
    const decoded = await getAuth(getAdminApp()).verifyIdToken(idToken, true);
    const email = (decoded.email || '').toLowerCase();
    const isBootstrap = decoded.email_verified === true && email === BOOTSTRAP_ADMIN_EMAIL;

    if (isBootstrap) {
      return {
        ok: true,
        admin: {
          uid: decoded.uid,
          email: decoded.email || BOOTSTRAP_ADMIN_EMAIL,
          role: 'super_admin',
        },
      };
    }

    const adminSnap = await getAdminDb().collection('admins').doc(decoded.uid).get();
    if (!adminSnap.exists) {
      return { ok: false, status: 403, error: 'Account is not authorized to manage push notifications.' };
    }
    const role = adminSnap.data()?.role;
    if (role !== 'super_admin' && role !== 'editor') {
      return { ok: false, status: 403, error: 'Only super_admin or editor roles can send push notifications.' };
    }

    return {
      ok: true,
      admin: {
        uid: decoded.uid,
        email: decoded.email || String(adminSnap.data()?.email || ''),
        role,
      },
    };
  } catch {
    return { ok: false, status: 401, error: 'Session token could not be verified. Please sign in again.' };
  }
}
