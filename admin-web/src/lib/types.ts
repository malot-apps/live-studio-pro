export type AdminTab =
  | 'overview'
  | 'analytics'
  | 'branding'
  | 'updates'
  | 'ads'
  | 'packages'
  | 'payments'
  | 'announcements'
  | 'developer'
  | 'support'
  | 'admins'
  | 'logs';

export interface BrandingConfig {
  appName: string;
  tagline: string;
  logoUrl: string;
  accentTheme: string;
}

export interface UpdatesConfig {
  latestVersionCode: number;
  latestVersionName: string;
  changelog: string;
  apkUrl: string;
  sha256: string;
  forceUpdate: boolean;
  minSupportedVersionCode: number;
}

export interface AdsConfig {
  enabled: boolean;
  bannerEnabled: boolean;
  nativeEnabled: boolean;
  interstitialEnabled: boolean;
  rewardedEnabled: boolean;
  testMode: boolean;
  interstitialMinIntervalSec: number;
  rewardedAdFreeMinutes: number;
  primaryNetwork: 'unity_ads' | 'start_io';
  fallbackEnabled: boolean;
  unityGameId: string;
  unityBannerUnitId: string;
  unityInterstitialUnitId: string;
  unityRewardedUnitId: string;
  startIoAppId: string;
}

export interface PremiumPackageRow {
  id: string;
  name: string;
  tagline: string;
  priceBdt: number;
  priceUsd: number;
  durationDays: number;
  features: string[];
  removeAds: boolean;
  unlockMultiDest: boolean;
  unlockProThemes: boolean;
  prioritySupport: boolean;
  popular: boolean;
  enabled: boolean;
}

export interface PaymentMethodCfg {
  enabled: boolean;
  number: string;
  accountType: 'Personal' | 'Merchant' | 'Agent';
  instructions: string;
}

export interface PaymentMethodsDoc {
  bkash: PaymentMethodCfg;
  nagad: PaymentMethodCfg;
  rocket: PaymentMethodCfg;
  generalNote: string;
}

export interface PaymentRequestRow {
  id: string;
  userId: string;
  userEmail: string;
  packageId: string;
  packageName: string;
  durationDays: number;
  amountBdt: number;
  method: 'bkash' | 'nagad' | 'rocket';
  senderNumber: string;
  transactionId: string;
  note: string;
  status: 'pending' | 'approved' | 'rejected';
  adminNote: string;
  createdAtMs: number;
  reviewedAtMs: number;
  activatedExpiresAtMs: number;
}

export interface EntitlementRow {
  userId: string;
  active: boolean;
  packageName: string;
  durationDays: number;
  expiresAtMs: number;
}

export interface JoinPromptConfig {
  enabled: boolean;
  title: string;
  body: string;
  ctaLabel: string;
  platform: 'telegram' | 'whatsapp' | 'youtube' | 'facebook' | 'website' | 'github';
  intervalHours: number;
  maxShows: number;
}

export interface MaintenanceConfig {
  enabled: boolean;
  title: string;
  message: string;
  eta: string;
}

export interface AnnouncementConfig {
  enabled: boolean;
  title: string;
  body: string;
  actionLabel: string;
  actionUrl: string;
  level: 'info' | 'update' | 'warning';
}

export interface FeatureFlagsConfig {
  multiDestinationEnabled: boolean;
  autoUpdaterEnabled: boolean;
  cloudSyncEnabled: boolean;
  audioDspEnabled: boolean;
  bengaliEnabled: boolean;
  supportCenterEnabled: boolean;
}

export interface DeveloperConfig {
  name: string;
  role: string;
  photoUrl: string;
  bio: string;
  email: string;
  phone: string;
}

export interface SocialConfig {
  facebook: string;
  youtube: string;
  telegram: string;
  whatsapp: string;
  website: string;
  github: string;
}

export interface InstallationRow {
  id: string;
  userId: string;
  appVersionCode: number;
  appVersionName: string;
  deviceModel: string;
  osVersion: string;
  language: string;
  lastActiveAtMs: number;
  createdAtMs: number;
}

export interface SessionRow {
  id: string;
  durationSec: number;
  resolution: string;
  fps: number;
  codec: string;
  avgBitrateKbps: number;
  droppedFrames: number;
  status: string;
  createdAtMs: number;
}

export interface CrashRow {
  id: string;
  appVersion: string;
  deviceModel: string;
  osVersion: string;
  errorType: string;
  summary: string;
  stackTrace: string;
  createdAtMs: number;
}

export interface TicketRow {
  id: string;
  userId: string;
  subject: string;
  message: string;
  category: string;
  status: 'open' | 'in_progress' | 'resolved' | 'closed';
  adminReply: string;
  appVersion: string;
  createdAtMs: number;
}

export interface AdminUserRow {
  uid: string;
  email: string;
  displayName: string;
  role: 'super_admin' | 'editor' | 'support';
}

export interface AdminLogRow {
  id: string;
  adminEmail: string;
  action: string;
  target: string;
  summary: string;
  createdAtMs: number;
}

export interface PushNotificationRow {
  id: string;
  type: 'announcement' | 'maintenance';
  topic: 'all_users' | 'announcements' | 'maintenance' | 'updates';
  title: string;
  body: string;
  eta: string;
  actionUrl: string;
  priority: 'normal' | 'high';
  dryRun: boolean;
  fcmMessageId: string;
  sentByEmail: string;
  status: 'sent' | 'dry_run';
  createdAtMs: number;
}

export interface FcmServerStatus {
  configured: boolean;
  projectId: string | null;
  message: string;
}
