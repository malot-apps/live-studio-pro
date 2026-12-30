'use client';

import React, { useCallback, useEffect, useState } from 'react';
import { onAuthStateChanged, signInWithPopup, signOut, type User } from 'firebase/auth';
import {
  collection,
  deleteDoc,
  doc,
  getDoc,
  getDocs,
  limit,
  orderBy,
  query,
  serverTimestamp,
  setDoc,
  updateDoc,
} from 'firebase/firestore';
import {
  Activity,
  Bell,
  CreditCard,
  Download,
  LayoutDashboard,
  LogOut,
  Package,
  Palette,
  Radio,
  ScrollText,
  Shield,
  Headphones,
  TrendingUp,
  UserCircle,
  AlertTriangle,
} from 'lucide-react';
import {
  ADMIN_BOOTSTRAP_EMAIL,
  auth,
  db,
  googleProvider,
  isFirebaseConfigured,
} from '@/lib/firebase';
import type {
  AdminLogRow,
  AdminTab,
  AdminUserRow,
  AdsConfig,
  AnnouncementConfig,
  BrandingConfig,
  CrashRow,
  DeveloperConfig,
  EntitlementRow,
  FeatureFlagsConfig,
  InstallationRow,
  JoinPromptConfig,
  MaintenanceConfig,
  PaymentMethodsDoc,
  PaymentRequestRow,
  PremiumPackageRow,
  PushNotificationRow,
  SessionRow,
  SocialConfig,
  TicketRow,
  UpdatesConfig,
} from '@/lib/types';
import {
  AdsForm,
  AnnouncementsAndMaintenanceForm,
  BrandingAndFlagsForm,
  DeveloperAndSocialForm,
  UpdatesForm,
} from '@/components/ConfigForms';
import {
  AdminsRbacTab,
  AnalyticsAndCrashesTab,
  AuditLogsTab,
  OverviewTab,
  SupportCenterTab,
} from '@/components/OperationsTabs';
import { FcmPushPanel } from '@/components/FcmPushPanel';
import { PackagesAndPaymentsForm, PaymentRequestsTab } from '@/components/MonetizationAdminTabs';

const DEFAULT_ADS: AdsConfig = {
  enabled: false,
  bannerEnabled: true,
  nativeEnabled: true,
  interstitialEnabled: false,
  rewardedEnabled: true,
  testMode: true,
  interstitialMinIntervalSec: 180,
  rewardedAdFreeMinutes: 60,
  primaryNetwork: 'unity_ads',
  fallbackEnabled: true,
  unityGameId: '',
  unityBannerUnitId: 'Banner_Android',
  unityInterstitialUnitId: 'Interstitial_Android',
  unityRewardedUnitId: 'Rewarded_Android',
  startIoAppId: '',
};

const DEFAULT_PACKAGES: PremiumPackageRow[] = [
  {
    id: 'starter_7d',
    name: 'Weekly Ad-Free',
    tagline: 'Try distraction-free broadcasting',
    priceBdt: 49,
    priceUsd: 0.5,
    durationDays: 7,
    features: ['Remove all banner & interstitial ads', 'All Pro accent themes', 'Priority support badge'],
    removeAds: true,
    unlockMultiDest: false,
    unlockProThemes: true,
    prioritySupport: false,
    popular: false,
    enabled: true,
  },
  {
    id: 'pro_30d',
    name: 'Studio Pro Monthly',
    tagline: 'Most popular for active creators',
    priceBdt: 149,
    priceUsd: 1.49,
    durationDays: 30,
    features: ['Remove all banner, native & interstitial ads', 'Unlimited multi-destination RTMP targets', 'All Pro studio accent themes', 'Priority in-app support'],
    removeAds: true,
    unlockMultiDest: true,
    unlockProThemes: true,
    prioritySupport: true,
    popular: true,
    enabled: true,
  },
  {
    id: 'pro_365d',
    name: 'Creator Annual',
    tagline: 'Best value — save over 35%',
    priceBdt: 1199,
    priceUsd: 10.99,
    durationDays: 365,
    features: ['365 days completely ad-free', 'Unlimited multi-destination RTMP targets', 'All Pro studio accent themes', 'Priority support & early feature access'],
    removeAds: true,
    unlockMultiDest: true,
    unlockProThemes: true,
    prioritySupport: true,
    popular: false,
    enabled: true,
  },
];

const DEFAULT_PAYMENT_METHODS: PaymentMethodsDoc = {
  bkash: { enabled: true, number: '', accountType: 'Personal', instructions: 'Open bKash → Send Money → Copy TrxID.' },
  nagad: { enabled: true, number: '', accountType: 'Personal', instructions: 'Open Nagad → Send Money → Copy TrxID.' },
  rocket: { enabled: true, number: '', accountType: 'Personal', instructions: 'Open Rocket → Send Money → Copy TrxID.' },
  generalNote: 'Payments are manually verified by an admin. Approved packages activate automatically for the exact duration.',
};

const DEFAULT_JOIN_PROMPT: JoinPromptConfig = {
  enabled: false,
  title: 'Join the Live Studio Pro Community',
  body: 'Get broadcast tips, update notes, and fast help from fellow mobile creators.',
  ctaLabel: 'Join Now',
  platform: 'telegram',
  intervalHours: 72,
  maxShows: 3,
};

const NAV_ITEMS: { id: AdminTab; label: string; icon: React.FC<{ className?: string }> }[] = [
  { id: 'overview', label: 'Overview', icon: LayoutDashboard },
  { id: 'analytics', label: 'Analytics & Crashes', icon: TrendingUp },
  { id: 'branding', label: 'Branding & Flags', icon: Palette },
  { id: 'updates', label: 'Update Manager', icon: Download },
  { id: 'ads', label: 'Ads Mediation', icon: Activity },
  { id: 'packages', label: 'Packages & Pay Info', icon: Package },
  { id: 'payments', label: 'Payment Requests', icon: CreditCard },
  { id: 'announcements', label: 'Alerts & Maintenance', icon: Bell },
  { id: 'developer', label: 'Developer & Social', icon: UserCircle },
  { id: 'support', label: 'Support Center', icon: Headphones },
  { id: 'admins', label: 'RBAC Admins', icon: Shield },
  { id: 'logs', label: 'Activity Logs', icon: ScrollText },
];

export default function AdminDashboardPage() {
  const [user, setUser] = useState<User | null>(null);
  const [authLoading, setAuthLoading] = useState(true);
  const [tab, setTab] = useState<AdminTab>('overview');
  const [saving, setSaving] = useState(false);
  const [statusMsg, setStatusMsg] = useState('');

  const [branding, setBranding] = useState<BrandingConfig>({ appName: 'Live Studio Pro', tagline: 'Pro Mobile Broadcast Platform', logoUrl: '', accentTheme: 'obsidian_cyan' });
  const [features, setFeatures] = useState<FeatureFlagsConfig>({ multiDestinationEnabled: true, autoUpdaterEnabled: true, cloudSyncEnabled: true, audioDspEnabled: true, bengaliEnabled: true, supportCenterEnabled: true });
  const [updates, setUpdates] = useState<UpdatesConfig>({ latestVersionCode: 300, latestVersionName: '3.0.0', changelog: '', apkUrl: 'https://github.com/malot-apps/live-studio-pro/releases/latest/download/LiveStudioPro.apk', sha256: '', forceUpdate: false, minSupportedVersionCode: 1 });
  const [ads, setAds] = useState<AdsConfig>(DEFAULT_ADS);
  const [packages, setPackages] = useState<PremiumPackageRow[]>(DEFAULT_PACKAGES);
  const [paymentMethods, setPaymentMethods] = useState<PaymentMethodsDoc>(DEFAULT_PAYMENT_METHODS);
  const [joinPrompt, setJoinPrompt] = useState<JoinPromptConfig>(DEFAULT_JOIN_PROMPT);
  const [maintenance, setMaintenance] = useState<MaintenanceConfig>({ enabled: false, title: 'Scheduled Maintenance', message: '', eta: '' });
  const [announcement, setAnnouncement] = useState<AnnouncementConfig>({ enabled: false, title: '', body: '', actionLabel: '', actionUrl: '', level: 'info' });
  const [developer, setDeveloper] = useState<DeveloperConfig>({ name: 'Malot Apps', role: 'Lead Engineer', photoUrl: '', bio: '', email: ADMIN_BOOTSTRAP_EMAIL, phone: '' });
  const [social, setSocial] = useState<SocialConfig>({ facebook: '', youtube: '', telegram: '', whatsapp: '', website: 'https://github.com/malot-apps/live-studio-pro', github: 'https://github.com/malot-apps/live-studio-pro' });

  const [installations, setInstallations] = useState<InstallationRow[]>([]);
  const [sessions, setSessions] = useState<SessionRow[]>([]);
  const [crashes, setCrashes] = useState<CrashRow[]>([]);
  const [tickets, setTickets] = useState<TicketRow[]>([]);
  const [admins, setAdmins] = useState<AdminUserRow[]>([]);
  const [logs, setLogs] = useState<AdminLogRow[]>([]);
  const [pushHistory, setPushHistory] = useState<PushNotificationRow[]>([]);
  const [paymentRequests, setPaymentRequests] = useState<PaymentRequestRow[]>([]);
  const [entitlements, setEntitlements] = useState<EntitlementRow[]>([]);

  useEffect(() => {
    if (!auth) {
      setAuthLoading(false);
      return;
    }
    return onAuthStateChanged(auth, (u) => {
      setUser(u);
      setAuthLoading(false);
    });
  }, []);

  const loadAll = useCallback(async () => {
    if (!db || !user) return;
    try {
      const readDoc = async <T,>(id: string, fallback: T): Promise<T> => {
        const snap = await getDoc(doc(db!, 'config', id));
        return snap.exists() ? ({ ...fallback, ...snap.data() } as T) : fallback;
      };
      setBranding(await readDoc('branding', branding));
      setFeatures(await readDoc('features', features));
      setUpdates(await readDoc('updates', updates));
      setAds(await readDoc('ads', DEFAULT_ADS));
      const pkgSnap = await getDoc(doc(db, 'config', 'packages'));
      if (pkgSnap.exists() && Array.isArray(pkgSnap.data()?.items) && pkgSnap.data()!.items.length > 0) {
        setPackages(pkgSnap.data()!.items as PremiumPackageRow[]);
      }
      setPaymentMethods(await readDoc('payments', DEFAULT_PAYMENT_METHODS));
      setJoinPrompt(await readDoc('join_prompt', DEFAULT_JOIN_PROMPT));
      setMaintenance(await readDoc('maintenance', maintenance));
      setAnnouncement(await readDoc('announcements', announcement));
      setDeveloper(await readDoc('developer', developer));
      setSocial(await readDoc('social', social));

      const instSnap = await getDocs(query(collection(db, 'installations'), limit(200)));
      setInstallations(
        instSnap.docs.map((d) => {
          const x = d.data();
          return {
            id: d.id,
            userId: x.userId || '',
            appVersionCode: x.appVersionCode || 0,
            appVersionName: x.appVersionName || '',
            deviceModel: x.deviceModel || 'Unknown',
            osVersion: x.osVersion || '',
            language: x.language || 'en',
            lastActiveAtMs: x.lastActiveAt?.toMillis?.() || 0,
            createdAtMs: x.createdAt?.toMillis?.() || 0,
          };
        }),
      );

      const sessSnap = await getDocs(query(collection(db, 'broadcast_sessions'), orderBy('createdAt', 'desc'), limit(100)));
      setSessions(
        sessSnap.docs.map((d) => {
          const x = d.data();
          return {
            id: d.id,
            durationSec: x.durationSec || 0,
            resolution: x.resolution || '',
            fps: x.fps || 30,
            codec: x.codec || 'H.264',
            avgBitrateKbps: x.avgBitrateKbps || 0,
            droppedFrames: x.droppedFrames || 0,
            status: x.status || 'completed',
            createdAtMs: x.createdAt?.toMillis?.() || 0,
          };
        }),
      );

      const crashSnap = await getDocs(query(collection(db, 'crash_reports'), orderBy('createdAt', 'desc'), limit(100)));
      setCrashes(
        crashSnap.docs.map((d) => {
          const x = d.data();
          return {
            id: d.id,
            appVersion: x.appVersion || '',
            deviceModel: x.deviceModel || '',
            osVersion: x.osVersion || '',
            errorType: x.errorType || 'Exception',
            summary: x.summary || '',
            stackTrace: x.stackTrace || '',
            createdAtMs: x.createdAt?.toMillis?.() || 0,
          };
        }),
      );

      const tickSnap = await getDocs(query(collection(db, 'support_tickets'), orderBy('createdAt', 'desc'), limit(100)));
      setTickets(
        tickSnap.docs.map((d) => {
          const x = d.data();
          return {
            id: d.id,
            userId: x.userId || '',
            subject: x.subject || '',
            message: x.message || '',
            category: x.category || 'other',
            status: x.status || 'open',
            adminReply: x.adminReply || '',
            appVersion: x.appVersion || '',
            createdAtMs: x.createdAt?.toMillis?.() || 0,
          };
        }),
      );

      const adminSnap = await getDocs(collection(db, 'admins'));
      setAdmins(adminSnap.docs.map((d) => ({ uid: d.id, ...(d.data() as Omit<AdminUserRow, 'uid'>) })));

      const logSnap = await getDocs(query(collection(db, 'admin_logs'), orderBy('createdAt', 'desc'), limit(100)));
      setLogs(
        logSnap.docs.map((d) => {
          const x = d.data();
          return {
            id: d.id,
            adminEmail: x.adminEmail || '',
            action: x.action || '',
            target: x.target || '',
            summary: x.summary || '',
            createdAtMs: x.createdAt?.toMillis?.() || 0,
          };
        }),
      );

      const pushSnap = await getDocs(query(collection(db, 'push_notifications'), orderBy('createdAt', 'desc'), limit(50)));
      setPushHistory(
        pushSnap.docs.map((d) => {
          const x = d.data();
          return {
            id: d.id,
            type: x.type === 'maintenance' ? 'maintenance' : 'announcement',
            topic: x.topic || 'all_users',
            title: x.title || '',
            body: x.body || '',
            eta: x.eta || '',
            actionUrl: x.actionUrl || '',
            priority: x.priority === 'high' ? 'high' : 'normal',
            dryRun: Boolean(x.dryRun),
            fcmMessageId: x.fcmMessageId || '',
            sentByEmail: x.sentByEmail || '',
            status: x.status === 'dry_run' ? 'dry_run' : 'sent',
            createdAtMs: x.createdAt?.toMillis?.() || 0,
          };
        }),
      );

      const paySnap = await getDocs(query(collection(db, 'payment_requests'), orderBy('createdAt', 'desc'), limit(150)));
      setPaymentRequests(
        paySnap.docs.map((d) => {
          const x = d.data();
          return {
            id: d.id,
            userId: x.userId || '',
            userEmail: x.userEmail || '',
            packageId: x.packageId || '',
            packageName: x.packageName || '',
            durationDays: x.durationDays || 0,
            amountBdt: x.amountBdt || 0,
            method: x.method || 'bkash',
            senderNumber: x.senderNumber || '',
            transactionId: x.transactionId || '',
            note: x.note || '',
            status: x.status || 'pending',
            adminNote: x.adminNote || '',
            createdAtMs: x.createdAt?.toMillis?.() || 0,
            reviewedAtMs: x.reviewedAt?.toMillis?.() || 0,
            activatedExpiresAtMs: x.activatedExpiresAt?.toMillis?.() || 0,
          };
        }),
      );

      const entSnap = await getDocs(query(collection(db, 'user_entitlements'), limit(200)));
      setEntitlements(
        entSnap.docs.map((d) => {
          const x = d.data();
          return {
            userId: d.id,
            active: Boolean(x.active),
            packageName: x.packageName || '',
            durationDays: x.durationDays || 0,
            expiresAtMs: x.expiresAt?.toMillis?.() || 0,
          };
        }),
      );
    } catch (e) {
      setStatusMsg(`Permission or fetch notice: ${e instanceof Error ? e.message : String(e)}`);
    }
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [user]);

  useEffect(() => {
    if (user) loadAll();
  }, [user, loadAll]);

  async function writeConfig(docId: string, data: Record<string, unknown>, summary: string) {
    if (!db || !user) return;
    setSaving(true);
    setStatusMsg('');
    try {
      await setDoc(doc(db, 'config', docId), {
        ...data,
        updatedBy: user.uid,
        updatedAt: serverTimestamp(),
      });
      await setDoc(doc(db, 'admin_logs', `log_${Date.now()}`), {
        adminUid: user.uid,
        adminEmail: user.email || ADMIN_BOOTSTRAP_EMAIL,
        action: `update_${docId}`,
        target: `config/${docId}`,
        summary,
        createdAt: serverTimestamp(),
      });
      setStatusMsg(`Saved ${docId} configuration.`);
      await loadAll();
    } catch (e) {
      setStatusMsg(`Save failed: ${e instanceof Error ? e.message : String(e)}`);
    } finally {
      setSaving(false);
    }
  }

  if (!isFirebaseConfigured) {
    return (
      <div className="flex min-h-screen items-center justify-center p-6">
        <div className="panel-card max-w-lg space-y-3 text-center">
          <AlertTriangle className="mx-auto h-10 w-10 text-amber-400" />
          <h1 className="text-xl font-bold">Configure Firebase Environment Variables</h1>
          <p className="text-sm text-slate-400">
            Copy <code className="text-cyan-signal">.env.example</code> to <code className="text-cyan-signal">.env.local</code> (or set them in Vercel Project Settings) with your Firebase Web SDK keys. Never add service-account private keys here.
          </p>
        </div>
      </div>
    );
  }

  if (authLoading) {
    return <div className="flex min-h-screen items-center justify-center text-sm text-slate-400">Loading Admin Command Center…</div>;
  }

  if (!user) {
    return (
      <div className="flex min-h-screen items-center justify-center p-6">
        <div className="panel-card max-w-md space-y-5 text-center">
          <Radio className="mx-auto h-12 w-12 text-cyan-signal" />
          <div>
            <h1 className="text-2xl font-bold">Live Studio Pro Admin</h1>
            <p className="mt-1 text-sm text-slate-400">Sign in with your verified administrator Google account.</p>
          </div>
          <button onClick={() => auth && signInWithPopup(auth, googleProvider)} className="btn-primary w-full">
            Sign in with Google
          </button>
        </div>
      </div>
    );
  }

  return (
    <div className="flex min-h-screen flex-col md:flex-row">
      <aside className="w-full border-b border-console-border bg-console p-4 md:w-64 md:border-b-0 md:border-r">
        <div className="mb-6 flex items-center gap-2.5 px-2">
          <Radio className="h-6 w-6 text-cyan-signal" />
          <div>
            <div className="text-sm font-bold">Live Studio Pro</div>
            <div className="text-xs text-slate-400">Admin v4.0</div>
          </div>
        </div>
        <nav className="flex flex-wrap gap-1 md:flex-col">
          {NAV_ITEMS.map((item) => {
            const Icon = item.icon;
            const active = tab === item.id;
            return (
              <button
                key={item.id}
                onClick={() => setTab(item.id)}
                className={`flex items-center gap-2.5 rounded-xl px-3 py-2 text-left text-sm transition ${
                  active ? 'bg-cyan-signal/15 font-semibold text-cyan-signal' : 'text-slate-300 hover:bg-console-high'
                }`}
              >
                <Icon className="h-4 w-4 shrink-0" />
                <span>{item.label}</span>
              </button>
            );
          })}
        </nav>
        <div className="mt-6 border-t border-console-border pt-4">
          <div className="truncate px-2 text-xs text-slate-400">{user.email}</div>
          <button onClick={() => auth && signOut(auth)} className="btn-secondary mt-2 w-full">
            <LogOut className="h-4 w-4" /> Sign Out
          </button>
        </div>
      </aside>

      <main className="flex-1 p-5 md:p-8">
        <div className="mb-6 flex flex-wrap items-center justify-between gap-3">
          <h1 className="text-2xl font-bold capitalize">{NAV_ITEMS.find((n) => n.id === tab)?.label}</h1>
          {statusMsg && <div className="rounded-xl border border-cyan-signal/40 bg-cyan-signal/10 px-3 py-1.5 text-xs text-cyan-signal">{statusMsg}</div>}
        </div>

        {tab === 'overview' && <OverviewTab installations={installations} sessions={sessions} crashes={crashes} tickets={tickets} />}
        {tab === 'analytics' && (
          <AnalyticsAndCrashesTab
            installations={installations}
            crashes={crashes}
            onDeleteCrash={async (id) => {
              if (!db) return;
              await deleteDoc(doc(db, 'crash_reports', id));
              await loadAll();
            }}
          />
        )}
        {tab === 'branding' && (
          <BrandingAndFlagsForm
            branding={branding}
            features={features}
            saving={saving}
            onSaveBranding={(b) => writeConfig('branding', { ...b }, `Updated branding (${b.appName})`)}
            onSaveFeatures={(f) => writeConfig('features', { ...f }, 'Updated remote feature flags')}
          />
        )}
        {tab === 'updates' && (
          <UpdatesForm
            updates={updates}
            saving={saving}
            onSave={(u) => writeConfig('updates', { ...u }, `Published update v${u.latestVersionName} (${u.latestVersionCode})`)}
          />
        )}
        {tab === 'ads' && (
          <AdsForm
            ads={ads}
            saving={saving}
            onSave={(a) => writeConfig('ads', { ...a }, `Ads enabled=${a.enabled}, primary=${a.primaryNetwork}, fallback=${a.fallbackEnabled}, testMode=${a.testMode}`)}
          />
        )}
        {tab === 'packages' && (
          <PackagesAndPaymentsForm
            packages={packages}
            paymentMethods={paymentMethods}
            saving={saving}
            onSavePackages={(items) => writeConfig('packages', { items }, `Updated ${items.length} premium package(s)`)}
            onSavePaymentMethods={(docVal) => writeConfig('payments', { ...docVal }, 'Updated bKash/Nagad/Rocket payment instructions')}
          />
        )}
        {tab === 'payments' && (
          <PaymentRequestsTab
            requests={paymentRequests}
            entitlements={entitlements}
            getIdToken={() => user.getIdToken()}
            onRefresh={loadAll}
          />
        )}
        {tab === 'announcements' && (
          <div className="space-y-6">
            <FcmPushPanel
              getIdToken={() => user.getIdToken()}
              history={pushHistory}
              onAfterSend={loadAll}
              onDeleteHistory={async (id) => {
                if (!db) return;
                await deleteDoc(doc(db, 'push_notifications', id));
                await loadAll();
              }}
            />
            <AnnouncementsAndMaintenanceForm
              announcement={announcement}
              maintenance={maintenance}
              saving={saving}
              onSaveAnnouncement={(a) => writeConfig('announcements', { ...a }, `Announcement enabled=${a.enabled}`)}
              onSaveMaintenance={(m) => writeConfig('maintenance', { ...m }, `Maintenance enabled=${m.enabled}`)}
            />
          </div>
        )}
        {tab === 'developer' && (
          <DeveloperAndSocialForm
            developer={developer}
            social={social}
            joinPrompt={joinPrompt}
            saving={saving}
            onSaveDeveloper={(d) => writeConfig('developer', { ...d }, `Updated developer profile (${d.name})`)}
            onSaveSocial={(s) => writeConfig('social', { ...s }, 'Updated social links')}
            onSaveJoinPrompt={(j) => writeConfig('join_prompt', { ...j }, `Join prompt enabled=${j.enabled}, platform=${j.platform}`)}
          />
        )}
        {tab === 'support' && (
          <SupportCenterTab
            tickets={tickets}
            onReply={async (id, status, reply) => {
              if (!db || !user) return;
              await updateDoc(doc(db, 'support_tickets', id), { status, adminReply: reply, updatedAt: serverTimestamp() });
              await setDoc(doc(db, 'admin_logs', `log_${Date.now()}`), {
                adminUid: user.uid,
                adminEmail: user.email || ADMIN_BOOTSTRAP_EMAIL,
                action: 'ticket_reply',
                target: `support_tickets/${id}`,
                summary: `Set status=${status}`,
                createdAt: serverTimestamp(),
              });
              await loadAll();
            }}
          />
        )}
        {tab === 'admins' && (
          <AdminsRbacTab
            admins={admins}
            onAddAdmin={async (uid, email, displayName, role) => {
              if (!db || !user) return;
              await setDoc(doc(db, 'admins', uid), { email, displayName, role, createdAt: serverTimestamp(), updatedAt: serverTimestamp() });
              await setDoc(doc(db, 'admin_logs', `log_${Date.now()}`), {
                adminUid: user.uid,
                adminEmail: user.email || ADMIN_BOOTSTRAP_EMAIL,
                action: 'admin_add',
                target: `admins/${uid}`,
                summary: `Assigned ${role} to ${email}`,
                createdAt: serverTimestamp(),
              });
              await loadAll();
            }}
            onDeleteAdmin={async (uid) => {
              if (!db) return;
              await deleteDoc(doc(db, 'admins', uid));
              await loadAll();
            }}
          />
        )}
        {tab === 'logs' && <AuditLogsTab logs={logs} />}
      </main>
    </div>
  );
}
