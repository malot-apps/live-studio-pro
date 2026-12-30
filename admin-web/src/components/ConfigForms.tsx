'use client';

import React, { useState } from 'react';
import { Save } from 'lucide-react';
import type {
  AdsConfig,
  AnnouncementConfig,
  BrandingConfig,
  DeveloperConfig,
  FeatureFlagsConfig,
  MaintenanceConfig,
  SocialConfig,
  UpdatesConfig,
} from '@/lib/types';

function Toggle({
  label,
  description,
  checked,
  onChange,
}: {
  label: string;
  description?: string;
  checked: boolean;
  onChange: (v: boolean) => void;
}) {
  return (
    <label className="flex cursor-pointer items-center justify-between gap-4 rounded-xl border border-console-border bg-obsidian px-4 py-3">
      <div>
        <div className="text-sm font-medium text-slate-100">{label}</div>
        {description && <div className="text-xs text-slate-400">{description}</div>}
      </div>
      <input
        type="checkbox"
        checked={checked}
        onChange={(e) => onChange(e.target.checked)}
        className="h-5 w-5 accent-[#00D4FF]"
      />
    </label>
  );
}

export function BrandingAndFlagsForm({
  branding,
  features,
  onSaveBranding,
  onSaveFeatures,
  saving,
}: {
  branding: BrandingConfig;
  features: FeatureFlagsConfig;
  onSaveBranding: (b: BrandingConfig) => Promise<void>;
  onSaveFeatures: (f: FeatureFlagsConfig) => Promise<void>;
  saving: boolean;
}) {
  const [b, setB] = useState(branding);
  const [f, setF] = useState(features);

  return (
    <div className="grid gap-6 lg:grid-cols-2">
      <div className="panel-card space-y-4">
        <h2 className="text-lg font-semibold">App Branding & Theme</h2>
        <div>
          <label className="mb-1 block text-xs text-slate-400">App Name</label>
          <input className="input-field" value={b.appName} onChange={(e) => setB({ ...b, appName: e.target.value })} />
        </div>
        <div>
          <label className="mb-1 block text-xs text-slate-400">Tagline</label>
          <input className="input-field" value={b.tagline} onChange={(e) => setB({ ...b, tagline: e.target.value })} />
        </div>
        <div>
          <label className="mb-1 block text-xs text-slate-400">Logo URL (HTTPS)</label>
          <input className="input-field" placeholder="https://..." value={b.logoUrl} onChange={(e) => setB({ ...b, logoUrl: e.target.value })} />
        </div>
        <div>
          <label className="mb-1 block text-xs text-slate-400">Default Accent Theme</label>
          <select className="input-field" value={b.accentTheme} onChange={(e) => setB({ ...b, accentTheme: e.target.value })}>
            <option value="obsidian_cyan">Obsidian Cyan</option>
            <option value="crimson_studio">Crimson Studio</option>
            <option value="emerald_broadcast">Emerald Broadcast</option>
            <option value="violet_deck">Violet Deck</option>
          </select>
        </div>
        <button disabled={saving} onClick={() => onSaveBranding(b)} className="btn-primary w-full">
          <Save className="h-4 w-4" /> Save Branding
        </button>
      </div>

      <div className="panel-card space-y-3">
        <h2 className="text-lg font-semibold">Remote Feature Flags</h2>
        <Toggle label="Multi-Destination RTMP" checked={f.multiDestinationEnabled} onChange={(v) => setF({ ...f, multiDestinationEnabled: v })} />
        <Toggle label="GitHub Auto-Updater" checked={f.autoUpdaterEnabled} onChange={(v) => setF({ ...f, autoUpdaterEnabled: v })} />
        <Toggle label="Cloud Sync & Telemetry" checked={f.cloudSyncEnabled} onChange={(v) => setF({ ...f, cloudSyncEnabled: v })} />
        <Toggle label="Audio DSP & Noise Controls" checked={f.audioDspEnabled} onChange={(v) => setF({ ...f, audioDspEnabled: v })} />
        <Toggle label="Bengali Language Switch" checked={f.bengaliEnabled} onChange={(v) => setF({ ...f, bengaliEnabled: v })} />
        <Toggle label="In-App Support Center" checked={f.supportCenterEnabled} onChange={(v) => setF({ ...f, supportCenterEnabled: v })} />
        <button disabled={saving} onClick={() => onSaveFeatures(f)} className="btn-primary w-full">
          <Save className="h-4 w-4" /> Save Feature Flags
        </button>
      </div>
    </div>
  );
}

export function UpdatesForm({
  updates,
  onSave,
  saving,
}: {
  updates: UpdatesConfig;
  onSave: (u: UpdatesConfig) => Promise<void>;
  saving: boolean;
}) {
  const [u, setU] = useState(updates);

  return (
    <div className="panel-card max-w-3xl space-y-4">
      <h2 className="text-lg font-semibold">APK Update Manager</h2>
      <p className="text-xs text-slate-400">
        Android compares versionCode/versionName against GitHub Latest Release and this config, verifies SHA-256 and signing certificates, and triggers Android&apos;s secure PackageInstaller.
      </p>
      <div className="grid gap-4 sm:grid-cols-3">
        <div>
          <label className="mb-1 block text-xs text-slate-400">Latest versionCode</label>
          <input type="number" className="input-field" value={u.latestVersionCode} onChange={(e) => setU({ ...u, latestVersionCode: Number(e.target.value) })} />
        </div>
        <div>
          <label className="mb-1 block text-xs text-slate-400">Latest versionName</label>
          <input className="input-field" value={u.latestVersionName} onChange={(e) => setU({ ...u, latestVersionName: e.target.value })} />
        </div>
        <div>
          <label className="mb-1 block text-xs text-slate-400">Min Supported Code</label>
          <input type="number" className="input-field" value={u.minSupportedVersionCode} onChange={(e) => setU({ ...u, minSupportedVersionCode: Number(e.target.value) })} />
        </div>
      </div>
      <div>
        <label className="mb-1 block text-xs text-slate-400">Official APK URL (HTTPS)</label>
        <input className="input-field" value={u.apkUrl} onChange={(e) => setU({ ...u, apkUrl: e.target.value })} />
      </div>
      <div>
        <label className="mb-1 block text-xs text-slate-400">SHA-256 Checksum (64 hex chars)</label>
        <input className="input-field font-mono text-xs" placeholder="Leave blank to use GitHub .sha256 asset" value={u.sha256} onChange={(e) => setU({ ...u, sha256: e.target.value })} />
      </div>
      <div>
        <label className="mb-1 block text-xs text-slate-400">Changelog</label>
        <textarea rows={4} className="input-field" value={u.changelog} onChange={(e) => setU({ ...u, changelog: e.target.value })} />
      </div>
      <Toggle label="Mandatory / Force Update" description="Blocks dismissing the update dialog until installed." checked={u.forceUpdate} onChange={(v) => setU({ ...u, forceUpdate: v })} />
      <button disabled={saving} onClick={() => onSave(u)} className="btn-primary">
        <Save className="h-4 w-4" /> Publish Update Metadata
      </button>
    </div>
  );
}

export function AdsForm({
  ads,
  onSave,
  saving,
}: {
  ads: AdsConfig;
  onSave: (a: AdsConfig) => Promise<void>;
  saving: boolean;
}) {
  const [a, setA] = useState(ads);
  return (
    <div className="panel-card max-w-2xl space-y-4">
      <h2 className="text-lg font-semibold">Monetization & Ads Manager</h2>
      <p className="text-xs text-slate-400">
        All ad placements are unconditionally suppressed inside the Android app while broadcasting or recording is active.
      </p>
      <Toggle label="Master Ads Switch" description="Turns all Banner, Native, and Interstitial placements ON/OFF remotely." checked={a.enabled} onChange={(v) => setA({ ...a, enabled: v })} />
      <Toggle label="Test Mode" description="Serve safe test/preview slots before linking production fill." checked={a.testMode} onChange={(v) => setA({ ...a, testMode: v })} />
      <div className="grid gap-3 sm:grid-cols-3">
        <Toggle label="Banner" checked={a.bannerEnabled} onChange={(v) => setA({ ...a, bannerEnabled: v })} />
        <Toggle label="Native" checked={a.nativeEnabled} onChange={(v) => setA({ ...a, nativeEnabled: v })} />
        <Toggle label="Interstitial" checked={a.interstitialEnabled} onChange={(v) => setA({ ...a, interstitialEnabled: v })} />
      </div>
      <div className="grid gap-4 sm:grid-cols-2">
        <div>
          <label className="mb-1 block text-xs text-slate-400">Interstitial Min Interval (sec)</label>
          <input type="number" min={30} max={86400} className="input-field" value={a.interstitialMinIntervalSec} onChange={(e) => setA({ ...a, interstitialMinIntervalSec: Number(e.target.value) })} />
        </div>
        <div>
          <label className="mb-1 block text-xs text-slate-400">Start.io App ID (Optional)</label>
          <input className="input-field font-mono" value={a.startIoAppId} onChange={(e) => setA({ ...a, startIoAppId: e.target.value })} />
        </div>
      </div>
      <button disabled={saving} onClick={() => onSave(a)} className="btn-primary">
        <Save className="h-4 w-4" /> Save Ads Config
      </button>
    </div>
  );
}

export function AnnouncementsAndMaintenanceForm({
  announcement,
  maintenance,
  onSaveAnnouncement,
  onSaveMaintenance,
  saving,
}: {
  announcement: AnnouncementConfig;
  maintenance: MaintenanceConfig;
  onSaveAnnouncement: (a: AnnouncementConfig) => Promise<void>;
  onSaveMaintenance: (m: MaintenanceConfig) => Promise<void>;
  saving: boolean;
}) {
  const [ann, setAnn] = useState(announcement);
  const [mnt, setMnt] = useState(maintenance);

  return (
    <div className="grid gap-6 lg:grid-cols-2">
      <div className="panel-card space-y-4">
        <h2 className="text-lg font-semibold">Remote Announcement Banner</h2>
        <Toggle label="Show Announcement" checked={ann.enabled} onChange={(v) => setAnn({ ...ann, enabled: v })} />
        <input className="input-field" placeholder="Title" value={ann.title} onChange={(e) => setAnn({ ...ann, title: e.target.value })} />
        <textarea rows={3} className="input-field" placeholder="Message body" value={ann.body} onChange={(e) => setAnn({ ...ann, body: e.target.value })} />
        <div className="grid gap-3 sm:grid-cols-2">
          <input className="input-field" placeholder="Action Label" value={ann.actionLabel} onChange={(e) => setAnn({ ...ann, actionLabel: e.target.value })} />
          <input className="input-field" placeholder="https://action-url" value={ann.actionUrl} onChange={(e) => setAnn({ ...ann, actionUrl: e.target.value })} />
        </div>
        <select className="input-field" value={ann.level} onChange={(e) => setAnn({ ...ann, level: e.target.value as AnnouncementConfig['level'] })}>
          <option value="info">Info</option>
          <option value="update">Update</option>
          <option value="warning">Warning</option>
        </select>
        <button disabled={saving} onClick={() => onSaveAnnouncement(ann)} className="btn-primary w-full">
          <Save className="h-4 w-4" /> Save Announcement
        </button>
      </div>

      <div className="panel-card space-y-4">
        <h2 className="text-lg font-semibold">Maintenance Mode</h2>
        <Toggle label="Enable Maintenance Notice" description="Shows notice banner inside app; local broadcasting remains unaffected." checked={mnt.enabled} onChange={(v) => setMnt({ ...mnt, enabled: v })} />
        <input className="input-field" placeholder="Title" value={mnt.title} onChange={(e) => setMnt({ ...mnt, title: e.target.value })} />
        <textarea rows={3} className="input-field" placeholder="Maintenance explanation" value={mnt.message} onChange={(e) => setMnt({ ...mnt, message: e.target.value })} />
        <input className="input-field" placeholder="ETA (e.g. 20 minutes)" value={mnt.eta} onChange={(e) => setMnt({ ...mnt, eta: e.target.value })} />
        <button disabled={saving} onClick={() => onSaveMaintenance(mnt)} className="btn-primary w-full">
          <Save className="h-4 w-4" /> Save Maintenance Mode
        </button>
      </div>
    </div>
  );
}

export function DeveloperAndSocialForm({
  developer,
  social,
  onSaveDeveloper,
  onSaveSocial,
  saving,
}: {
  developer: DeveloperConfig;
  social: SocialConfig;
  onSaveDeveloper: (d: DeveloperConfig) => Promise<void>;
  onSaveSocial: (s: SocialConfig) => Promise<void>;
  saving: boolean;
}) {
  const [d, setD] = useState(developer);
  const [s, setS] = useState(social);

  return (
    <div className="grid gap-6 lg:grid-cols-2">
      <div className="panel-card space-y-3">
        <h2 className="text-lg font-semibold">Developer Profile</h2>
        <input className="input-field" placeholder="Name" value={d.name} onChange={(e) => setD({ ...d, name: e.target.value })} />
        <input className="input-field" placeholder="Role / Title" value={d.role} onChange={(e) => setD({ ...d, role: e.target.value })} />
        <input className="input-field" placeholder="Photo URL (https://...)" value={d.photoUrl} onChange={(e) => setD({ ...d, photoUrl: e.target.value })} />
        <textarea rows={3} className="input-field" placeholder="Bio" value={d.bio} onChange={(e) => setD({ ...d, bio: e.target.value })} />
        <div className="grid gap-3 sm:grid-cols-2">
          <input className="input-field" placeholder="Email" value={d.email} onChange={(e) => setD({ ...d, email: e.target.value })} />
          <input className="input-field" placeholder="Phone" value={d.phone} onChange={(e) => setD({ ...d, phone: e.target.value })} />
        </div>
        <button disabled={saving} onClick={() => onSaveDeveloper(d)} className="btn-primary w-full">
          <Save className="h-4 w-4" /> Save Profile
        </button>
      </div>

      <div className="panel-card space-y-3">
        <h2 className="text-lg font-semibold">Social & Community Links (HTTPS)</h2>
        {(['facebook', 'youtube', 'telegram', 'whatsapp', 'website', 'github'] as const).map((k) => (
          <div key={k}>
            <label className="mb-1 block text-xs capitalize text-slate-400">{k}</label>
            <input className="input-field" placeholder={`https://${k}.com/...`} value={s[k]} onChange={(e) => setS({ ...s, [k]: e.target.value })} />
          </div>
        ))}
        <button disabled={saving} onClick={() => onSaveSocial(s)} className="btn-primary w-full">
          <Save className="h-4 w-4" /> Save Social Links
        </button>
      </div>
    </div>
  );
}
