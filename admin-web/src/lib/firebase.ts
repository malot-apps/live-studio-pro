import { initializeApp, getApps, getApp } from 'firebase/app';
import { getAuth, GoogleAuthProvider } from 'firebase/auth';
import { getFirestore } from 'firebase/firestore';

const firebaseConfig = {
  apiKey: process.env.NEXT_PUBLIC_FIREBASE_API_KEY || '',
  authDomain: process.env.NEXT_PUBLIC_FIREBASE_AUTH_DOMAIN || 'gen-lang-client-0098598904.firebaseapp.com',
  projectId: process.env.NEXT_PUBLIC_FIREBASE_PROJECT_ID || 'gen-lang-client-0098598904',
  appId: process.env.NEXT_PUBLIC_FIREBASE_APP_ID || '',
};

export const DATABASE_ID =
  process.env.NEXT_PUBLIC_FIRESTORE_DATABASE_ID ||
  'ai-studio-android-livestud-1c4884ae-fb0e-4e7b-b35f-420a9881b11a';

export const ADMIN_BOOTSTRAP_EMAIL =
  process.env.NEXT_PUBLIC_ADMIN_BOOTSTRAP_EMAIL || 'tonmoymirmoloy@gmail.com';

export const isFirebaseConfigured = Boolean(firebaseConfig.apiKey && firebaseConfig.appId);

const app = isFirebaseConfigured ? (getApps().length ? getApp() : initializeApp(firebaseConfig)) : null;

export const auth = app ? getAuth(app) : null;
export const db = app ? getFirestore(app, DATABASE_ID) : null;
export const googleProvider = new GoogleAuthProvider();
