const { test, before, after, beforeEach } = require('node:test');
const { readFileSync } = require('node:fs');
const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require('@firebase/rules-unit-testing');

const PROJECT_ID = process.env.GCP_PROJECT || 'demo-no-project';
const DATABASE_ID = 'ai-studio-android-livestud-1c4884ae-fb0e-4e7b-b35f-420a9881b11a';
const ADMIN_EMAIL = 'tonmoymirmoloy@gmail.com';

let testEnv;

before(async () => {
  const rules = readFileSync('firestore.rules', 'utf8');
  testEnv = await initializeTestEnvironment({
    projectId: PROJECT_ID,
    firestore: {
      databaseId: DATABASE_ID,
      rules,
      host: '127.0.0.1',
      port: 8085,
    },
  });
});

beforeEach(async () => {
  await testEnv.clearFirestore();
});

after(async () => {
  await testEnv.cleanup();
});

function adminCtx() {
  return testEnv.authenticatedContext('admin-uid', {
    email: ADMIN_EMAIL,
    email_verified: true,
  });
}

function spoofAdminCtx() {
  return testEnv.authenticatedContext('spoof-uid', {
    email: ADMIN_EMAIL,
    email_verified: false,
  });
}

function userCtx(uid) {
  return testEnv.authenticatedContext(uid, {
    email: `${uid}@example.com`,
    email_verified: true,
  });
}

test('public can get allowed config doc but cannot list or write', async () => {
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx.firestore().doc('config/updates').set({
      latestVersionCode: 300,
      latestVersionName: '3.0.0',
      changelog: 'Initial v3.0 release',
      apkUrl: 'https://github.com/malot-apps/live-studio-pro/releases/latest/download/LiveStudioPro.apk',
      sha256: '',
      forceUpdate: false,
      updatedBy: 'admin-uid',
      updatedAt: new Date(Date.now() - 1000),
    });
  });

  const anonDb = testEnv.unauthenticatedContext().firestore();
  await assertSucceeds(anonDb.doc('config/updates').get());
  await assertFails(anonDb.collection('config').get());
  await assertFails(anonDb.doc('config/updates').update({ forceUpdate: true }));
});

test('verified admin can write valid config, spoofed unverified email cannot', async () => {
  const payload = {
    enabled: true,
    bannerEnabled: true,
    nativeEnabled: false,
    interstitialEnabled: true,
    testMode: true,
    interstitialMinIntervalSec: 180,
    startIoAppId: '',
    updatedBy: 'admin-uid',
    updatedAt: new Date(Date.now() - 500),
  };
  await assertSucceeds(adminCtx().firestore().doc('config/ads').set(payload));
  await assertFails(
    spoofAdminCtx().firestore().doc('config/ads').set({ ...payload, updatedBy: 'spoof-uid' })
  );
  await assertFails(
    userCtx('alice').firestore().doc('config/ads').set({ ...payload, updatedBy: 'alice' })
  );
});

test('config rejects javascript or http apkUrl', async () => {
  await assertFails(
    adminCtx().firestore().doc('config/updates').set({
      latestVersionCode: 301,
      latestVersionName: '3.0.1',
      changelog: 'Bad URL',
      apkUrl: 'http://evil.example.com/app.apk',
      sha256: '',
      forceUpdate: false,
      updatedBy: 'admin-uid',
      updatedAt: new Date(Date.now() - 500),
    })
  );
});

test('user profiles and presets are strictly owner-isolated', async () => {
  const now = new Date(Date.now() - 1000);
  const aliceDb = userCtx('alice').firestore();
  const bobDb = userCtx('bob').firestore();

  await assertSucceeds(
    aliceDb.doc('users/alice').set({
      displayName: 'Alice',
      language: 'bn',
      themeId: 'obsidian_cyan',
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertFails(bobDb.doc('users/alice').get());
  await assertFails(aliceDb.collection('users').get());
  await assertSucceeds(
    aliceDb.doc('users/alice/presets/default_scene').set({
      name: 'Main Desk',
      payloadJson: '{"scene":"Main"}',
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertFails(bobDb.doc('users/alice/presets/default_scene').get());
  await assertSucceeds(adminCtx().firestore().doc('users/alice').get());
});

test('installations and sessions enforce owner uid and no future timestamps', async () => {
  const now = new Date(Date.now() - 1000);
  const future = new Date(Date.now() + 3600 * 1000);
  const aliceDb = userCtx('alice').firestore();
  const bobDb = userCtx('bob').firestore();

  await assertSucceeds(
    aliceDb.doc('installations/inst_123').set({
      userId: 'alice',
      appVersionCode: 300,
      appVersionName: '3.0.0',
      deviceModel: 'Pixel 8',
      osVersion: '15',
      language: 'en',
      createdAt: now,
      lastActiveAt: now,
    })
  );
  await assertFails(
    aliceDb.doc('installations/inst_future').set({
      userId: 'alice',
      appVersionCode: 300,
      appVersionName: '3.0.0',
      deviceModel: 'Pixel 8',
      osVersion: '15',
      language: 'en',
      createdAt: future,
      lastActiveAt: future,
    })
  );
  await assertFails(bobDb.doc('installations/inst_123').get());
  await assertFails(bobDb.collection('installations').get());
  await assertSucceeds(adminCtx().firestore().collection('installations').get());

  await assertSucceeds(
    aliceDb.doc('broadcast_sessions/sess_1').set({
      userId: 'alice',
      installId: 'inst_123',
      durationSec: 600,
      resolution: '1080p',
      fps: 30,
      codec: 'H.264',
      avgBitrateKbps: 4500,
      droppedFrames: 2,
      status: 'completed',
      createdAt: now,
    })
  );
  await assertSucceeds(
    aliceDb.collection('broadcast_sessions').where('userId', '==', 'alice').get()
  );
  await assertFails(
    bobDb.collection('broadcast_sessions').where('userId', '==', 'alice').get()
  );
  await assertFails(
    aliceDb.doc('broadcast_sessions/sess_1').update({ durationSec: 999 })
  );
});

test('support tickets, crash reports, and admin logs enforce RBAC and immutability', async () => {
  const now = new Date(Date.now() - 1000);
  const aliceDb = userCtx('alice').firestore();
  const admDb = adminCtx().firestore();

  await assertSucceeds(
    aliceDb.doc('support_tickets/tick_1').set({
      userId: 'alice',
      subject: 'Audio sync question',
      message: 'How do I adjust mic delay?',
      category: 'streaming',
      status: 'open',
      adminReply: '',
      appVersion: '3.0.0',
      createdAt: now,
      updatedAt: now,
    })
  );
  // Alice cannot spoof adminReply or self-close via update
  await assertFails(
    aliceDb.doc('support_tickets/tick_1').update({ status: 'resolved', adminReply: 'fixed', updatedAt: now })
  );
  // Admin can reply and resolve
  await assertSucceeds(
    admDb.doc('support_tickets/tick_1').update({
      status: 'resolved',
      adminReply: 'Use the Audio DSP panel.',
      updatedAt: new Date(Date.now() - 200),
    })
  );
  // Crash report create allowed for signed-in user, read only by admin
  await assertSucceeds(
    aliceDb.doc('crash_reports/cr_1').set({
      userId: 'alice',
      installId: 'inst_123',
      appVersion: '3.0.0',
      deviceModel: 'Pixel 8',
      osVersion: '15',
      errorType: 'IllegalStateException',
      summary: 'Test crash',
      stackTrace: 'at com.example.Test(Test.kt:10)',
      createdAt: now,
    })
  );
  await assertFails(aliceDb.doc('crash_reports/cr_1').get());
  await assertSucceeds(admDb.doc('crash_reports/cr_1').get());

  // Admin logs are append-only by admin
  await assertSucceeds(
    admDb.doc('admin_logs/log_1').set({
      adminUid: 'admin-uid',
      adminEmail: ADMIN_EMAIL,
      action: 'ticket_reply',
      target: 'support_tickets/tick_1',
      summary: 'Resolved ticket',
      createdAt: now,
    })
  );
  await assertFails(admDb.doc('admin_logs/log_1').update({ summary: 'tampered' }));
  await assertFails(admDb.doc('admin_logs/log_1').delete());
});

test('push_notifications are admin-read only and forbid client-side writes', async () => {
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx.firestore(DATABASE_ID).doc('push_notifications/pn_1').set({
      type: 'maintenance',
      topic: 'maintenance',
      title: 'Scheduled Maintenance',
      body: 'Servers restarting briefly.',
      status: 'sent',
      dryRun: false,
      sentByEmail: ADMIN_EMAIL,
      createdAt: new Date(Date.now() - 1000),
    });
  });

  const anonDb = testEnv.unauthenticatedContext().firestore(DATABASE_ID);
  const aliceDb = testEnv.authenticatedContext('alice', { email: 'alice@example.com', email_verified: true }).firestore(DATABASE_ID);
  const admDb = testEnv.authenticatedContext('admin-uid', { email: ADMIN_EMAIL, email_verified: true }).firestore(DATABASE_ID);

  await assertFails(anonDb.doc('push_notifications/pn_1').get());
  await assertFails(aliceDb.doc('push_notifications/pn_1').get());
  await assertSucceeds(admDb.doc('push_notifications/pn_1').get());

  // Even admin clients cannot spoof push dispatch records directly from the browser
  await assertFails(
    admDb.doc('push_notifications/pn_fake').set({
      type: 'announcement',
      topic: 'all_users',
      title: 'Fake',
      body: 'Bypass attempt',
      status: 'sent',
      createdAt: new Date(Date.now() - 500),
    })
  );
  await assertFails(admDb.doc('push_notifications/pn_1').update({ title: 'Tampered' }));
  await assertFails(aliceDb.doc('push_notifications/pn_1').delete());
  await assertSucceeds(admDb.doc('push_notifications/pn_1').delete());
});

test('payment_requests validate BD phone & trxId and block client approval/updates', async () => {
  const aliceDb = testEnv.authenticatedContext('alice', { email: 'alice@example.com', email_verified: true }).firestore(DATABASE_ID);
  const bobDb = testEnv.authenticatedContext('bob', { email: 'bob@example.com', email_verified: true }).firestore(DATABASE_ID);
  const admDb = testEnv.authenticatedContext('admin-uid', { email: ADMIN_EMAIL, email_verified: true }).firestore(DATABASE_ID);
  const now = new Date(Date.now() - 1000);

  // Valid pending request succeeds
  await assertSucceeds(
    aliceDb.doc('payment_requests/pay_1').set({
      userId: 'alice',
      userEmail: 'alice@example.com',
      packageId: 'pro_30d',
      packageName: 'Studio Pro Monthly',
      durationDays: 30,
      amountBdt: 149,
      method: 'bkash',
      senderNumber: '01712345678',
      transactionId: 'BKS9A23X7Q',
      note: 'Monthly pro',
      status: 'pending',
      adminNote: '',
      createdAt: now,
    })
  );

  // Self-approved request denied
  await assertFails(
    aliceDb.doc('payment_requests/pay_evil').set({
      userId: 'alice',
      packageId: 'pro_30d',
      packageName: 'Studio Pro Monthly',
      durationDays: 30,
      amountBdt: 149,
      method: 'nagad',
      senderNumber: '01812345678',
      transactionId: 'NGD1234567',
      status: 'approved',
      createdAt: now,
    })
  );

  // Invalid phone denied
  await assertFails(
    aliceDb.doc('payment_requests/pay_bad_phone').set({
      userId: 'alice',
      packageId: 'pro_30d',
      packageName: 'Studio Pro Monthly',
      durationDays: 30,
      amountBdt: 149,
      method: 'rocket',
      senderNumber: '12345',
      transactionId: 'RCK1234567',
      status: 'pending',
      createdAt: now,
    })
  );

  // Cross-user read denied, owner & admin read allowed
  await assertFails(bobDb.doc('payment_requests/pay_1').get());
  await assertSucceeds(aliceDb.doc('payment_requests/pay_1').get());
  await assertSucceeds(admDb.doc('payment_requests/pay_1').get());

  // Even admin browser client cannot mutate payment_requests (must use server API transaction)
  await assertFails(admDb.doc('payment_requests/pay_1').update({ status: 'approved' }));
  await assertFails(aliceDb.doc('payment_requests/pay_1').delete());
});

test('user_entitlements are strictly server-write-only and owner/admin-read', async () => {
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx.firestore(DATABASE_ID).doc('user_entitlements/alice').set({
      userId: 'alice',
      active: true,
      packageId: 'pro_30d',
      packageName: 'Studio Pro Monthly',
      removeAds: true,
      expiresAt: new Date(Date.now() + 86400_000),
    });
  });

  const aliceDb = testEnv.authenticatedContext('alice', { email: 'alice@example.com', email_verified: true }).firestore(DATABASE_ID);
  const bobDb = testEnv.authenticatedContext('bob', { email: 'bob@example.com', email_verified: true }).firestore(DATABASE_ID);
  const admDb = testEnv.authenticatedContext('admin-uid', { email: ADMIN_EMAIL, email_verified: true }).firestore(DATABASE_ID);

  await assertSucceeds(aliceDb.doc('user_entitlements/alice').get());
  await assertFails(bobDb.doc('user_entitlements/alice').get());
  await assertSucceeds(admDb.doc('user_entitlements/alice').get());

  // Neither owner nor admin client can forge or extend entitlement expiry directly
  await assertFails(aliceDb.doc('user_entitlements/alice').update({ removeAds: true, expiresAt: new Date(Date.now() + 999999999) }));
  await assertFails(admDb.doc('user_entitlements/alice').set({ active: true }));
});
