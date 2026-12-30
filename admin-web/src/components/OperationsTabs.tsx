'use client';

import React, { useState } from 'react';
import { Trash2, Plus, Send } from 'lucide-react';
import type {
  AdminLogRow,
  AdminUserRow,
  CrashRow,
  InstallationRow,
  SessionRow,
  TicketRow,
} from '@/lib/types';

function KpiCard({ label, value, sub }: { label: string; value: string | number; sub?: string }) {
  return (
    <div className="panel-card">
      <div className="text-xs uppercase tracking-wider text-slate-400">{label}</div>
      <div className="mt-2 text-2xl font-bold text-slate-50">{value}</div>
      {sub && <div className="mt-1 text-xs text-cyan-signal">{sub}</div>}
    </div>
  );
}

export function OverviewTab({
  installations,
  sessions,
  crashes,
  tickets,
}: {
  installations: InstallationRow[];
  sessions: SessionRow[];
  crashes: CrashRow[];
  tickets: TicketRow[];
}) {
  const now = Date.now();
  const dayMs = 86_400_000;
  const dau = installations.filter((i) => now - i.lastActiveAtMs <= dayMs).length;
  const mau = installations.filter((i) => now - i.lastActiveAtMs <= 30 * dayMs).length;
  const newInstalls7d = installations.filter((i) => now - i.createdAtMs <= 7 * dayMs).length;
  const uniqueUsers = new Set(installations.map((i) => i.userId)).size;

  const versionCounts = new Map<string, number>();
  installations.forEach((i) => {
    const key = `v${i.appVersionName} (${i.appVersionCode})`;
    versionCounts.set(key, (versionCounts.get(key) || 0) + 1);
  });

  return (
    <div className="space-y-6">
      <div className="grid gap-4 sm:grid-cols-2 xl:grid-cols-4">
        <KpiCard label="Total Devices" value={installations.length} sub={`${uniqueUsers} signed-in accounts`} />
        <KpiCard label="DAU / MAU" value={`${dau} / ${mau}`} sub="Active last 24h / 30d" />
        <KpiCard label="New Installs (7d)" value={newInstalls7d} sub="From live Firestore records" />
        <KpiCard label="Broadcast Sessions" value={sessions.length} sub={`${crashes.length} crashes • ${tickets.filter((t) => t.status === 'open').length} open tickets`} />
      </div>

      <div className="grid gap-6 lg:grid-cols-2">
        <div className="panel-card">
          <h3 className="mb-3 text-sm font-semibold text-slate-200">Installed App Versions</h3>
          {versionCounts.size === 0 ? (
            <p className="text-sm text-slate-500">No devices have synced yet. Sign in from the Android app to populate live telemetry.</p>
          ) : (
            <div className="space-y-2">
              {Array.from(versionCounts.entries()).map(([ver, count]) => (
                <div key={ver} className="flex items-center justify-between rounded-xl bg-obsidian px-3 py-2 text-sm">
                  <span>{ver}</span>
                  <span className="font-semibold text-cyan-signal">{count}</span>
                </div>
              ))}
            </div>
          )}
        </div>

        <div className="panel-card">
          <h3 className="mb-3 text-sm font-semibold text-slate-200">Recent Broadcast Sessions</h3>
          {sessions.length === 0 ? (
            <p className="text-sm text-slate-500">No broadcast sessions recorded yet.</p>
          ) : (
            <div className="space-y-2">
              {sessions.slice(0, 6).map((s) => (
                <div key={s.id} className="flex items-center justify-between rounded-xl bg-obsidian px-3 py-2 text-xs">
                  <span>{s.resolution} • {s.fps}fps • {s.codec}</span>
                  <span className="text-slate-400">{Math.round(s.durationSec / 60)}m • {s.avgBitrateKbps} kbps • {s.status}</span>
                </div>
              ))}
            </div>
          )}
        </div>
      </div>
    </div>
  );
}

export function AnalyticsAndCrashesTab({
  installations,
  crashes,
  onDeleteCrash,
}: {
  installations: InstallationRow[];
  crashes: CrashRow[];
  onDeleteCrash: (id: string) => Promise<void>;
}) {
  const deviceCounts = new Map<string, number>();
  installations.forEach((i) => deviceCounts.set(i.deviceModel, (deviceCounts.get(i.deviceModel) || 0) + 1));

  return (
    <div className="grid gap-6 lg:grid-cols-2">
      <div className="panel-card">
        <h3 className="mb-3 text-lg font-semibold">Device Statistics</h3>
        {deviceCounts.size === 0 ? (
          <p className="text-sm text-slate-500">No device records yet.</p>
        ) : (
          <div className="space-y-2">
            {Array.from(deviceCounts.entries()).map(([model, count]) => (
              <div key={model} className="flex items-center justify-between rounded-xl bg-obsidian px-3 py-2 text-sm">
                <span>{model}</span>
                <span className="font-semibold text-cyan-signal">{count}</span>
              </div>
            ))}
          </div>
        )}
      </div>

      <div className="panel-card space-y-3">
        <h3 className="text-lg font-semibold">Crash Reports ({crashes.length})</h3>
        {crashes.length === 0 ? (
          <p className="text-sm text-slate-500">No crash reports uploaded.</p>
        ) : (
          crashes.map((c) => (
            <div key={c.id} className="rounded-xl border border-console-border bg-obsidian p-3 text-xs">
              <div className="flex items-start justify-between gap-2">
                <div>
                  <div className="font-semibold text-red-400">{c.errorType}</div>
                  <div className="text-slate-300">{c.summary}</div>
                  <div className="mt-1 text-slate-500">v{c.appVersion} • {c.deviceModel} • {c.osVersion}</div>
                </div>
                <button onClick={() => onDeleteCrash(c.id)} className="rounded-lg p-1.5 text-slate-400 hover:bg-red-500/20 hover:text-red-400">
                  <Trash2 className="h-4 w-4" />
                </button>
              </div>
            </div>
          ))
        )}
      </div>
    </div>
  );
}

export function SupportCenterTab({
  tickets,
  onReply,
}: {
  tickets: TicketRow[];
  onReply: (id: string, status: TicketRow['status'], reply: string) => Promise<void>;
}) {
  const [drafts, setDrafts] = useState<Record<string, { reply: string; status: TicketRow['status'] }>>({});

  return (
    <div className="panel-card space-y-4">
      <h2 className="text-lg font-semibold">Support Center ({tickets.length})</h2>
      {tickets.length === 0 ? (
        <p className="text-sm text-slate-500">No support tickets submitted yet.</p>
      ) : (
        tickets.map((t) => {
          const d = drafts[t.id] || { reply: t.adminReply, status: t.status };
          return (
            <div key={t.id} className="space-y-2 rounded-xl border border-console-border bg-obsidian p-4">
              <div className="flex items-center justify-between gap-2">
                <div className="font-semibold text-slate-100">{t.subject}</div>
                <span className="rounded-full bg-cyan-signal/15 px-2.5 py-0.5 text-xs font-medium uppercase text-cyan-signal">{t.status}</span>
              </div>
              <p className="text-sm text-slate-300">{t.message}</p>
              <div className="text-xs text-slate-500">Category: {t.category} • App v{t.appVersion}</div>
              <div className="grid gap-2 pt-2 sm:grid-cols-4">
                <select
                  className="input-field"
                  value={d.status}
                  onChange={(e) => setDrafts({ ...drafts, [t.id]: { ...d, status: e.target.value as TicketRow['status'] } })}
                >
                  <option value="open">Open</option>
                  <option value="in_progress">In Progress</option>
                  <option value="resolved">Resolved</option>
                  <option value="closed">Closed</option>
                </select>
                <input
                  className="input-field sm:col-span-2"
                  placeholder="Write admin reply..."
                  value={d.reply}
                  onChange={(e) => setDrafts({ ...drafts, [t.id]: { ...d, reply: e.target.value } })}
                />
                <button onClick={() => onReply(t.id, d.status, d.reply)} className="btn-primary">
                  <Send className="h-4 w-4" /> Reply
                </button>
              </div>
            </div>
          );
        })
      )}
    </div>
  );
}

export function AdminsRbacTab({
  admins,
  onAddAdmin,
  onDeleteAdmin,
}: {
  admins: AdminUserRow[];
  onAddAdmin: (uid: string, email: string, displayName: string, role: AdminUserRow['role']) => Promise<void>;
  onDeleteAdmin: (uid: string) => Promise<void>;
}) {
  const [uid, setUid] = useState('');
  const [email, setEmail] = useState('');
  const [name, setName] = useState('');
  const [role, setRole] = useState<AdminUserRow['role']>('editor');

  return (
    <div className="panel-card space-y-4">
      <h2 className="text-lg font-semibold">Role-Based Access Control (Admins)</h2>
      <div className="grid gap-3 md:grid-cols-5">
        <input className="input-field" placeholder="Firebase UID" value={uid} onChange={(e) => setUid(e.target.value)} />
        <input className="input-field" placeholder="Email" value={email} onChange={(e) => setEmail(e.target.value)} />
        <input className="input-field" placeholder="Display Name" value={name} onChange={(e) => setName(e.target.value)} />
        <select className="input-field" value={role} onChange={(e) => setRole(e.target.value as AdminUserRow['role'])}>
          <option value="super_admin">super_admin</option>
          <option value="editor">editor</option>
          <option value="support">support</option>
        </select>
        <button
          onClick={async () => {
            if (uid.trim() && email.trim() && name.trim()) {
              await onAddAdmin(uid.trim(), email.trim(), name.trim(), role);
              setUid('');
              setEmail('');
              setName('');
            }
          }}
          className="btn-primary"
        >
          <Plus className="h-4 w-4" /> Add Role
        </button>
      </div>
      <div className="space-y-2">
        {admins.map((a) => (
          <div key={a.uid} className="flex items-center justify-between rounded-xl bg-obsidian px-4 py-3 text-sm">
            <div>
              <div className="font-medium">{a.displayName} <span className="text-xs text-cyan-signal">({a.role})</span></div>
              <div className="text-xs text-slate-400">{a.email} • UID: {a.uid}</div>
            </div>
            <button onClick={() => onDeleteAdmin(a.uid)} className="rounded-lg p-1.5 text-slate-400 hover:text-red-400">
              <Trash2 className="h-4 w-4" />
            </button>
          </div>
        ))}
        {admins.length === 0 && <p className="text-sm text-slate-500">Only bootstrapped super admin is currently active.</p>}
      </div>
    </div>
  );
}

export function AuditLogsTab({ logs }: { logs: AdminLogRow[] }) {
  return (
    <div className="panel-card space-y-3">
      <h2 className="text-lg font-semibold">Immutable Admin Activity Logs</h2>
      {logs.length === 0 ? (
        <p className="text-sm text-slate-500">No admin changes logged yet.</p>
      ) : (
        <div className="space-y-2">
          {logs.map((l) => (
            <div key={l.id} className="flex flex-wrap items-center justify-between gap-2 rounded-xl bg-obsidian px-4 py-2.5 text-xs">
              <div>
                <span className="font-semibold text-cyan-signal">{l.action}</span>{' '}
                <span className="text-slate-300">{l.summary}</span>{' '}
                <span className="text-slate-500">({l.target})</span>
              </div>
              <div className="text-slate-500">{l.adminEmail}</div>
            </div>
          ))}
        </div>
      )}
    </div>
  );
}
