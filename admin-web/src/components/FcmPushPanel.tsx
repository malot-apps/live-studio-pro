'use client';

import React, { useCallback, useEffect, useState } from 'react';
import {
  AlertTriangle,
  BellRing,
  CheckCircle2,
  Megaphone,
  RefreshCw,
  Send,
  Smartphone,
  Trash2,
  Wrench,
} from 'lucide-react';
import type { FcmServerStatus, PushNotificationRow } from '@/lib/types';

const TOPIC_OPTIONS: { value: PushNotificationRow['topic']; label: string; hint: string }[] = [
  { value: 'all_users', label: 'All Mobile Users (all_users)', hint: 'Everyone subscribed to default app pushes' },
  { value: 'announcements', label: 'Announcements (announcements)', hint: 'Feature updates and news' },
  { value: 'maintenance', label: 'Maintenance Alerts (maintenance)', hint: 'Urgent downtime or server notices' },
  { value: 'updates', label: 'App Updates (updates)', hint: 'New APK release alerts' },
];

export function FcmPushPanel({
  getIdToken,
  history,
  onAfterSend,
  onDeleteHistory,
}: {
  getIdToken: () => Promise<string | null>;
  history: PushNotificationRow[];
  onAfterSend: () => Promise<void>;
  onDeleteHistory: (id: string) => Promise<void>;
}) {
  const [status, setStatus] = useState<FcmServerStatus | null>(null);
  const [checkingStatus, setCheckingStatus] = useState(false);

  const [type, setType] = useState<PushNotificationRow['type']>('announcement');
  const [topic, setTopic] = useState<PushNotificationRow['topic']>('announcements');
  const [title, setTitle] = useState('');
  const [body, setBody] = useState('');
  const [eta, setEta] = useState('');
  const [actionUrl, setActionUrl] = useState('');
  const [priority, setPriority] = useState<PushNotificationRow['priority']>('normal');
  const [alsoUpdateBanner, setAlsoUpdateBanner] = useState(true);
  const [dryRun, setDryRun] = useState(true);

  const [sending, setSending] = useState(false);
  const [feedback, setFeedback] = useState<{ kind: 'ok' | 'err'; text: string } | null>(null);

  const refreshStatus = useCallback(async () => {
    setCheckingStatus(true);
    try {
      const token = await getIdToken();
      if (!token) return;
      const res = await fetch('/api/fcm/status', {
        headers: { Authorization: `Bearer ${token}` },
        cache: 'no-store',
      });
      if (!res.ok) {
        const err = (await res.json().catch(() => ({}))) as { error?: string };
        setStatus({
          configured: false,
          projectId: null,
          message: err.error || 'Could not verify FCM server status.',
        });
        return;
      }
      const data = (await res.json()) as FcmServerStatus;
      setStatus(data);
    } catch {
      setStatus({
        configured: false,
        projectId: null,
        message: 'Status check unreachable. Ensure the Next.js server API routes are deployed.',
      });
    } finally {
      setCheckingStatus(false);
    }
  }, [getIdToken]);

  useEffect(() => {
    refreshStatus();
  }, [refreshStatus]);

  function applyTypePreset(nextType: PushNotificationRow['type']) {
    setType(nextType);
    if (nextType === 'maintenance') {
      setTopic('maintenance');
      setPriority('high');
      if (!title.trim()) setTitle('Scheduled Maintenance Alert');
      if (!body.trim()) setBody('Cloud sync and remote config may be briefly unavailable while we upgrade services. Local RTMP broadcasting remains unaffected.');
      if (!eta.trim()) setEta('20 minutes');
    } else {
      setTopic('announcements');
      setPriority('normal');
      if (title === 'Scheduled Maintenance Alert') setTitle('');
      if (eta === '20 minutes') setEta('');
    }
  }

  async function handleSend(e: React.FormEvent) {
    e.preventDefault();
    setFeedback(null);

    if (title.trim().length < 2) {
      setFeedback({ kind: 'err', text: 'Enter a title (at least 2 characters).' });
      return;
    }
    if (body.trim().length < 3) {
      setFeedback({ kind: 'err', text: 'Enter a message body (at least 3 characters).' });
      return;
    }
    if (actionUrl.trim() && !actionUrl.trim().startsWith('https://')) {
      setFeedback({ kind: 'err', text: 'Action URL must start with https://' });
      return;
    }

    setSending(true);
    try {
      const token = await getIdToken();
      if (!token) {
        setFeedback({ kind: 'err', text: 'Session expired. Please sign in again.' });
        return;
      }
      const res = await fetch('/api/fcm/send', {
        method: 'POST',
        headers: {
          'Content-Type': 'application/json',
          Authorization: `Bearer ${token}`,
        },
        body: JSON.stringify({
          type,
          topic,
          title: title.trim(),
          body: body.trim(),
          eta: type === 'maintenance' ? eta.trim() : '',
          actionUrl: actionUrl.trim(),
          priority,
          dryRun,
          alsoUpdateBanner,
        }),
      });
      const result = (await res.json().catch(() => ({}))) as {
        ok?: boolean;
        error?: string;
        fcmMessageId?: string;
        dryRun?: boolean;
        bannerUpdated?: boolean;
        warning?: string;
      };
      if (!res.ok || !result.ok) {
        setFeedback({ kind: 'err', text: result.error || `Dispatch failed (${res.status}).` });
        return;
      }
      const modeLabel = result.dryRun ? 'Dry-run validated' : 'Push notification sent';
      const bannerNote = result.bannerUpdated ? ' and in-app banner updated' : '';
      setFeedback({
        kind: 'ok',
        text: `${modeLabel}${bannerNote}. FCM ID: ${result.fcmMessageId || 'ok'}${result.warning ? ` (${result.warning})` : ''}`,
      });
      await onAfterSend();
    } catch {
      setFeedback({ kind: 'err', text: 'Network error contacting /api/fcm/send.' });
    } finally {
      setSending(false);
    }
  }

  const previewBody =
    type === 'maintenance' && eta.trim() && !body.toLowerCase().includes(eta.trim().toLowerCase())
      ? `${body.trim() || 'Maintenance details will appear here.'} (ETA: ${eta.trim()})`
      : body.trim() || 'Your push message preview will appear here.';

  return (
    <div className="space-y-6">
      <div className="panel-card space-y-5">
        <div className="flex flex-wrap items-start justify-between gap-3">
          <div>
            <div className="flex items-center gap-2">
              <BellRing className="h-5 w-5 text-cyan-signal" />
              <h2 className="text-lg font-semibold">Firebase Cloud Messaging (Push Dispatch)</h2>
            </div>
            <p className="mt-1 text-xs text-slate-400">
              Send real-time FCM HTTP v1 push notifications directly to subscribed Android devices. Credentials remain strictly server-side.
            </p>
          </div>
          <div className="flex items-center gap-2">
            {status?.configured ? (
              <span className="inline-flex items-center gap-1.5 rounded-full border border-emerald-500/40 bg-emerald-500/10 px-3 py-1 text-xs font-medium text-emerald-300">
                <CheckCircle2 className="h-3.5 w-3.5" />
                Connected ({status.projectId})
              </span>
            ) : (
              <span className="inline-flex items-center gap-1.5 rounded-full border border-amber-500/40 bg-amber-500/10 px-3 py-1 text-xs font-medium text-amber-300">
                <AlertTriangle className="h-3.5 w-3.5" />
                Server Credentials Required
              </span>
            )}
            <button
              type="button"
              onClick={refreshStatus}
              disabled={checkingStatus}
              className="btn-secondary !px-3 !py-1.5 text-xs"
              aria-label="Refresh FCM server status"
            >
              <RefreshCw className={`h-3.5 w-3.5 ${checkingStatus ? 'animate-spin' : ''}`} />
              Check
            </button>
          </div>
        </div>

        {status && !status.configured && (
          <div className="rounded-xl border border-amber-500/30 bg-amber-500/10 p-3.5 text-xs text-amber-100">
            <div className="font-semibold">Setup Required on Server (Vercel Environment Variables)</div>
            <p className="mt-1 text-amber-200/90">
              {status.message} Add <code className="rounded bg-obsidian px-1 py-0.5">FIREBASE_SERVICE_ACCOUNT_JSON</code> (or split{' '}
              <code className="rounded bg-obsidian px-1 py-0.5">FIREBASE_PROJECT_ID</code>,{' '}
              <code className="rounded bg-obsidian px-1 py-0.5">FIREBASE_CLIENT_EMAIL</code>,{' '}
              <code className="rounded bg-obsidian px-1 py-0.5">FIREBASE_PRIVATE_KEY</code>) as server-only env vars — never prefix with{' '}
              <code className="rounded bg-obsidian px-1 py-0.5">NEXT_PUBLIC_</code>. Ensure Cloud Messaging API (V1) is enabled in Firebase Console.
            </p>
          </div>
        )}

        <form onSubmit={handleSend} className="grid gap-6 lg:grid-cols-3">
          <div className="space-y-4 lg:col-span-2">
            <div className="grid gap-2 sm:grid-cols-2">
              <button
                type="button"
                onClick={() => applyTypePreset('announcement')}
                className={`flex items-center justify-center gap-2 rounded-xl border px-4 py-2.5 text-sm font-medium transition ${
                  type === 'announcement'
                    ? 'border-cyan-signal bg-cyan-signal/15 text-cyan-signal'
                    : 'border-console-border bg-obsidian text-slate-300 hover:bg-console-high'
                }`}
              >
                <Megaphone className="h-4 w-4" />
                Remote Announcement
              </button>
              <button
                type="button"
                onClick={() => applyTypePreset('maintenance')}
                className={`flex items-center justify-center gap-2 rounded-xl border px-4 py-2.5 text-sm font-medium transition ${
                  type === 'maintenance'
                    ? 'border-amber-400 bg-amber-500/15 text-amber-300'
                    : 'border-console-border bg-obsidian text-slate-300 hover:bg-console-high'
                }`}
              >
                <Wrench className="h-4 w-4" />
                Maintenance Alert
              </button>
            </div>

            <div className="grid gap-4 sm:grid-cols-2">
              <div>
                <label className="mb-1 block text-xs text-slate-400">Target Audience Topic</label>
                <select
                  className="input-field"
                  value={topic}
                  onChange={(e) => setTopic(e.target.value as PushNotificationRow['topic'])}
                >
                  {TOPIC_OPTIONS.map((t) => (
                    <option key={t.value} value={t.value}>
                      {t.label}
                    </option>
                  ))}
                </select>
              </div>
              <div>
                <label className="mb-1 block text-xs text-slate-400">Android Priority</label>
                <select
                  className="input-field"
                  value={priority}
                  onChange={(e) => setPriority(e.target.value as PushNotificationRow['priority'])}
                >
                  <option value="normal">Normal (Announcements channel)</option>
                  <option value="high">High (Urgent / wakes device)</option>
                </select>
              </div>
            </div>

            <div>
              <label className="mb-1 block text-xs text-slate-400">Notification Title ({title.length}/120)</label>
              <input
                className="input-field"
                maxLength={120}
                placeholder={type === 'maintenance' ? 'Scheduled Maintenance Alert' : 'New Live Studio Pro Feature'}
                value={title}
                onChange={(e) => setTitle(e.target.value)}
              />
            </div>

            <div>
              <label className="mb-1 block text-xs text-slate-400">Notification Body ({body.length}/500)</label>
              <textarea
                rows={3}
                className="input-field"
                maxLength={500}
                placeholder={
                  type === 'maintenance'
                    ? 'Explain what is affected and reassure creators that local broadcasting continues.'
                    : 'Share the announcement concisely for mobile users.'
                }
                value={body}
                onChange={(e) => setBody(e.target.value)}
              />
            </div>

            <div className="grid gap-4 sm:grid-cols-2">
              {type === 'maintenance' && (
                <div>
                  <label className="mb-1 block text-xs text-slate-400">Estimated Duration / ETA (Optional)</label>
                  <input
                    className="input-field"
                    maxLength={80}
                    placeholder="e.g. 20 minutes"
                    value={eta}
                    onChange={(e) => setEta(e.target.value)}
                  />
                </div>
              )}
              <div className={type === 'maintenance' ? '' : 'sm:col-span-2'}>
                <label className="mb-1 block text-xs text-slate-400">Action Link (Optional HTTPS URL)</label>
                <input
                  className="input-field"
                  maxLength={500}
                  placeholder="https://github.com/malot-apps/live-studio-pro"
                  value={actionUrl}
                  onChange={(e) => setActionUrl(e.target.value)}
                />
              </div>
            </div>

            <div className="grid gap-3 sm:grid-cols-2">
              <label className="flex cursor-pointer items-center justify-between gap-3 rounded-xl border border-console-border bg-obsidian px-3.5 py-2.5">
                <div>
                  <div className="text-xs font-medium text-slate-100">Dry-Run Mode</div>
                  <div className="text-[11px] text-slate-400">Validate via FCM without notifying devices</div>
                </div>
                <input
                  type="checkbox"
                  checked={dryRun}
                  onChange={(e) => setDryRun(e.target.checked)}
                  className="h-4 w-4 accent-[#00D4FF]"
                />
              </label>

              <label className="flex cursor-pointer items-center justify-between gap-3 rounded-xl border border-console-border bg-obsidian px-3.5 py-2.5">
                <div>
                  <div className="text-xs font-medium text-slate-100">Sync In-App Banner</div>
                  <div className="text-[11px] text-slate-400">
                    Also update {type === 'maintenance' ? 'config/maintenance' : 'config/announcements'}
                  </div>
                </div>
                <input
                  type="checkbox"
                  checked={alsoUpdateBanner}
                  onChange={(e) => setAlsoUpdateBanner(e.target.checked)}
                  className="h-4 w-4 accent-[#00D4FF]"
                />
              </label>
            </div>

            {feedback && (
              <div
                className={`rounded-xl border px-3.5 py-2.5 text-xs ${
                  feedback.kind === 'ok'
                    ? 'border-emerald-500/40 bg-emerald-500/10 text-emerald-200'
                    : 'border-red-500/40 bg-red-500/10 text-red-200'
                }`}
              >
                {feedback.text}
              </div>
            )}

            <button
              type="submit"
              disabled={sending || !status?.configured}
              className="btn-primary w-full disabled:cursor-not-allowed disabled:opacity-50"
            >
              <Send className="h-4 w-4" />
              {sending ? 'Dispatching…' : dryRun ? 'Validate Push Payload (Dry Run)' : 'Send Push Notification Now'}
            </button>
          </div>

          <div className="space-y-3">
            <div className="flex items-center gap-2 text-xs font-semibold uppercase tracking-wider text-slate-400">
              <Smartphone className="h-3.5 w-3.5" />
              Android Notification Preview
            </div>
            <div className="rounded-2xl border border-console-border bg-obsidian p-4 shadow-lg">
              <div className="flex items-center justify-between text-[11px] text-slate-400">
                <span className="font-semibold text-cyan-signal">Live Studio Pro</span>
                <span className="uppercase">{type === 'maintenance' ? 'High Priority' : priority}</span>
              </div>
              <div className="mt-2 text-sm font-semibold text-slate-100">
                {title.trim() || (type === 'maintenance' ? 'Scheduled Maintenance Alert' : 'Announcement Title')}
              </div>
              <p className="mt-1 whitespace-pre-line text-xs leading-relaxed text-slate-300">{previewBody}</p>
              <div className="mt-3 flex flex-wrap gap-1.5 text-[10px]">
                <span className="rounded-full bg-console-high px-2 py-0.5 text-slate-300">topic: {topic}</span>
                <span
                  className={`rounded-full px-2 py-0.5 ${
                    type === 'maintenance' ? 'bg-amber-500/20 text-amber-300' : 'bg-cyan-signal/15 text-cyan-signal'
                  }`}
                >
                  {type}
                </span>
              </div>
            </div>
          </div>
        </form>
      </div>

      <div className="panel-card space-y-3">
        <h3 className="text-lg font-semibold">Push Dispatch History ({history.length})</h3>
        {history.length === 0 ? (
          <p className="text-sm text-slate-500">No push notifications dispatched yet.</p>
        ) : (
          <div className="space-y-2">
            {history.map((item) => (
              <div key={item.id} className="flex flex-wrap items-start justify-between gap-3 rounded-xl border border-console-border bg-obsidian p-3 text-xs">
                <div className="min-w-0 flex-1 space-y-1">
                  <div className="flex flex-wrap items-center gap-2">
                    <span className="font-semibold text-slate-100">{item.title}</span>
                    <span
                      className={`rounded-full px-2 py-0.5 text-[10px] font-medium uppercase ${
                        item.type === 'maintenance' ? 'bg-amber-500/20 text-amber-300' : 'bg-cyan-signal/15 text-cyan-signal'
                      }`}
                    >
                      {item.type}
                    </span>
                    <span className="rounded-full bg-console-high px-2 py-0.5 text-[10px] text-slate-300">
                      {item.topic}
                    </span>
                    <span
                      className={`rounded-full px-2 py-0.5 text-[10px] uppercase ${
                        item.status === 'dry_run' ? 'bg-slate-700 text-slate-200' : 'bg-emerald-500/20 text-emerald-300'
                      }`}
                    >
                      {item.status}
                    </span>
                  </div>
                  <p className="text-slate-300">{item.body}</p>
                  <div className="text-[11px] text-slate-500">
                    By {item.sentByEmail}
                    {item.createdAtMs > 0 ? ` • ${new Date(item.createdAtMs).toLocaleString()}` : ''}
                    {item.eta ? ` • ETA: ${item.eta}` : ''}
                  </div>
                </div>
                <button
                  type="button"
                  onClick={() => onDeleteHistory(item.id)}
                  className="rounded-lg p-1.5 text-slate-400 hover:bg-red-500/20 hover:text-red-400"
                  aria-label="Delete push log entry"
                >
                  <Trash2 className="h-4 w-4" />
                </button>
              </div>
            ))}
          </div>
        )}
      </div>
    </div>
  );
}
