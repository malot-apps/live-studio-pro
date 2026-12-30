'use client';

import React, { useEffect, useMemo, useState } from 'react';
import { CheckCircle2, Clock, Plus, RefreshCw, Save, Trash2, XCircle, AlertTriangle } from 'lucide-react';
import type {
  EntitlementRow,
  PaymentMethodCfg,
  PaymentMethodsDoc,
  PaymentRequestRow,
  PremiumPackageRow,
} from '@/lib/types';

export function PackagesAndPaymentsForm({
  packages,
  paymentMethods,
  onSavePackages,
  onSavePaymentMethods,
  saving,
}: {
  packages: PremiumPackageRow[];
  paymentMethods: PaymentMethodsDoc;
  onSavePackages: (items: PremiumPackageRow[]) => Promise<void>;
  onSavePaymentMethods: (doc: PaymentMethodsDoc) => Promise<void>;
  saving: boolean;
}) {
  const [items, setItems] = useState<PremiumPackageRow[]>(packages);
  const [pm, setPm] = useState<PaymentMethodsDoc>(paymentMethods);

  useEffect(() => { setItems(packages); }, [packages]);
  useEffect(() => { setPm(paymentMethods); }, [paymentMethods]);

  const updatePkg = (idx: number, patch: Partial<PremiumPackageRow>) => {
    setItems((prev) => prev.map((row, i) => (i === idx ? { ...row, ...patch } : row)));
  };

  const addPkg = () => {
    if (items.length >= 12) return;
    setItems((prev) => [
      ...prev,
      {
        id: `pkg_${Date.now().toString(36)}`,
        name: 'New Plan',
        tagline: '',
        priceBdt: 99,
        priceUsd: 0.99,
        durationDays: 30,
        features: ['Remove all ads'],
        removeAds: true,
        unlockMultiDest: false,
        unlockProThemes: true,
        prioritySupport: false,
        popular: false,
        enabled: true,
      },
    ]);
  };

  const updateMethod = (key: 'bkash' | 'nagad' | 'rocket', patch: Partial<PaymentMethodCfg>) => {
    setPm((prev) => ({ ...prev, [key]: { ...prev[key], ...patch } }));
  };

  return (
    <div className="space-y-6">
      {/* Packages */}
      <div className="panel-card space-y-4">
        <div className="flex flex-wrap items-center justify-between gap-2">
          <div>
            <h2 className="text-lg font-semibold">Premium Packages</h2>
            <p className="text-xs text-slate-400">
              Server-side payment approvals read authoritative durations &amp; benefits directly from this list.
            </p>
          </div>
          <button type="button" onClick={addPkg} disabled={items.length >= 12} className="btn-secondary">
            <Plus className="h-4 w-4" /> Add Package
          </button>
        </div>

        <div className="space-y-3">
          {items.map((pkg, idx) => (
            <div key={pkg.id + idx} className="rounded-xl border border-console-border bg-obsidian p-4 space-y-3">
              <div className="grid gap-3 sm:grid-cols-4">
                <div>
                  <label className="mb-1 block text-xs text-slate-400">Package ID</label>
                  <input className="input-field font-mono text-xs" value={pkg.id} onChange={(e) => updatePkg(idx, { id: e.target.value.replace(/[^a-zA-Z0-9_-]/g, '') })} />
                </div>
                <div>
                  <label className="mb-1 block text-xs text-slate-400">Name</label>
                  <input className="input-field" value={pkg.name} onChange={(e) => updatePkg(idx, { name: e.target.value })} />
                </div>
                <div>
                  <label className="mb-1 block text-xs text-slate-400">Price (BDT ৳)</label>
                  <input type="number" min={1} className="input-field" value={pkg.priceBdt} onChange={(e) => updatePkg(idx, { priceBdt: Math.max(1, Number(e.target.value)) })} />
                </div>
                <div>
                  <label className="mb-1 block text-xs text-slate-400">Duration (Days)</label>
                  <input type="number" min={1} max={3650} className="input-field" value={pkg.durationDays} onChange={(e) => updatePkg(idx, { durationDays: Math.max(1, Number(e.target.value)) })} />
                </div>
              </div>
              <input className="input-field text-xs" placeholder="Tagline" value={pkg.tagline} onChange={(e) => updatePkg(idx, { tagline: e.target.value })} />
              <div>
                <label className="mb-1 block text-xs text-slate-400">Features (comma separated)</label>
                <input
                  className="input-field text-xs"
                  value={pkg.features.join(', ')}
                  onChange={(e) => updatePkg(idx, { features: e.target.value.split(',').map((s) => s.trim()).filter(Boolean) })}
                />
              </div>
              <div className="flex flex-wrap items-center gap-4 text-xs text-slate-300">
                <label className="flex items-center gap-1.5"><input type="checkbox" checked={pkg.enabled} onChange={(e) => updatePkg(idx, { enabled: e.target.checked })} className="accent-[#00D4FF]" /> Enabled</label>
                <label className="flex items-center gap-1.5"><input type="checkbox" checked={pkg.popular} onChange={(e) => updatePkg(idx, { popular: e.target.checked })} className="accent-[#00D4FF]" /> Popular</label>
                <label className="flex items-center gap-1.5"><input type="checkbox" checked={pkg.removeAds} onChange={(e) => updatePkg(idx, { removeAds: e.target.checked })} className="accent-[#00D4FF]" /> Remove Ads</label>
                <label className="flex items-center gap-1.5"><input type="checkbox" checked={pkg.unlockMultiDest} onChange={(e) => updatePkg(idx, { unlockMultiDest: e.target.checked })} className="accent-[#00D4FF]" /> Unlimited RTMP</label>
                <label className="flex items-center gap-1.5"><input type="checkbox" checked={pkg.unlockProThemes} onChange={(e) => updatePkg(idx, { unlockProThemes: e.target.checked })} className="accent-[#00D4FF]" /> Pro Themes</label>
                <button type="button" onClick={() => setItems((prev) => prev.filter((_, i) => i !== idx))} className="ml-auto flex items-center gap-1 text-red-400 hover:text-red-300">
                  <Trash2 className="h-3.5 w-3.5" /> Remove
                </button>
              </div>
            </div>
          ))}
        </div>

        <button disabled={saving} onClick={() => onSavePackages(items)} className="btn-primary">
          <Save className="h-4 w-4" /> Save Packages
        </button>
      </div>

      {/* Payment Methods */}
      <div className="panel-card space-y-4">
        <h2 className="text-lg font-semibold">bKash, Nagad &amp; Rocket Payment Instructions</h2>
        <div className="grid gap-4 lg:grid-cols-3">
          {(['bkash', 'nagad', 'rocket'] as const).map((key) => {
            const cfg = pm[key];
            return (
              <div key={key} className="rounded-xl border border-console-border bg-obsidian p-4 space-y-3">
                <div className="flex items-center justify-between">
                  <span className="font-semibold capitalize text-slate-100">{key === 'bkash' ? 'bKash' : key}</span>
                  <label className="flex items-center gap-1.5 text-xs text-slate-300">
                    <input type="checkbox" checked={cfg.enabled} onChange={(e) => updateMethod(key, { enabled: e.target.checked })} className="accent-[#00D4FF]" />
                    Enabled
                  </label>
                </div>
                <div>
                  <label className="mb-1 block text-xs text-slate-400">Wallet Number</label>
                  <input className="input-field font-mono" placeholder="01XXXXXXXXX" value={cfg.number} onChange={(e) => updateMethod(key, { number: e.target.value })} />
                </div>
                <div>
                  <label className="mb-1 block text-xs text-slate-400">Account Type</label>
                  <select className="input-field" value={cfg.accountType} onChange={(e) => updateMethod(key, { accountType: e.target.value as PaymentMethodCfg['accountType'] })}>
                    <option value="Personal">Personal</option>
                    <option value="Merchant">Merchant</option>
                    <option value="Agent">Agent</option>
                  </select>
                </div>
                <div>
                  <label className="mb-1 block text-xs text-slate-400">Instructions</label>
                  <textarea rows={3} className="input-field text-xs" value={cfg.instructions} onChange={(e) => updateMethod(key, { instructions: e.target.value })} />
                </div>
              </div>
            );
          })}
        </div>
        <div>
          <label className="mb-1 block text-xs text-slate-400">General Payment Note</label>
          <textarea rows={2} className="input-field text-xs" value={pm.generalNote} onChange={(e) => setPm({ ...pm, generalNote: e.target.value })} />
        </div>
        <button disabled={saving} onClick={() => onSavePaymentMethods(pm)} className="btn-primary">
          <Save className="h-4 w-4" /> Save Payment Instructions
        </button>
      </div>
    </div>
  );
}

export function PaymentRequestsTab({
  requests,
  entitlements,
  getIdToken,
  onRefresh,
}: {
  requests: PaymentRequestRow[];
  entitlements: EntitlementRow[];
  getIdToken: () => Promise<string>;
  onRefresh: () => Promise<void>;
}) {
  const [filter, setFilter] = useState<'all' | 'pending' | 'approved' | 'rejected'>('pending');
  const [notes, setNotes] = useState<Record<string, string>>({});
  const [busyId, setBusyId] = useState<string | null>(null);
  const [feedback, setFeedback] = useState('');

  const dupTrxKeys = useMemo(() => {
    const counts = new Map<string, number>();
    requests.forEach((r) => {
      const k = `${r.method}:${r.transactionId.toUpperCase()}`;
      counts.set(k, (counts.get(k) || 0) + 1);
    });
    return new Set([...counts.entries()].filter(([, c]) => c > 1).map(([k]) => k));
  }, [requests]);

  const filtered = useMemo(
    () => (filter === 'all' ? requests : requests.filter((r) => r.status === filter)),
    [requests, filter],
  );

  async function callApi(path: string, body?: Record<string, unknown>, idKey?: string) {
    setBusyId(idKey || path);
    setFeedback('');
    try {
      const token = await getIdToken();
      const res = await fetch(path, {
        method: 'POST',
        headers: {
          'Content-Type': 'application/json',
          Authorization: `Bearer ${token}`,
        },
        body: body ? JSON.stringify(body) : '{}',
      });
      const json = await res.json().catch(() => ({}));
      if (!res.ok) {
        setFeedback(`Error (${res.status}): ${json.error || 'Request failed.'}`);
      } else {
        setFeedback(
          path.includes('approve')
            ? `Approved! Activated ${json.packageName} (${json.durationDays}d) until ${new Date(json.expiresAtMs).toLocaleString()}.`
            : path.includes('reject')
            ? 'Payment request rejected.'
            : `Expiry sweep finished: ${json.expiredCount ?? 0} expired entitlement(s) restored to free tier.`,
        );
        await onRefresh();
      }
    } catch (e) {
      setFeedback(`Network error: ${e instanceof Error ? e.message : String(e)}`);
    } finally {
      setBusyId(null);
    }
  }

  return (
    <div className="space-y-6">
      <div className="panel-card flex flex-wrap items-center justify-between gap-3">
        <div className="flex flex-wrap gap-2">
          {(['pending', 'approved', 'rejected', 'all'] as const).map((f) => (
            <button
              key={f}
              onClick={() => setFilter(f)}
              className={`rounded-lg px-3 py-1.5 text-xs font-semibold capitalize transition ${
                filter === f ? 'bg-cyan-signal text-obsidian' : 'bg-console-high text-slate-300'
              }`}
            >
              {f} ({f === 'all' ? requests.length : requests.filter((r) => r.status === f).length})
            </button>
          ))}
        </div>
        <button
          disabled={busyId === 'expire'}
          onClick={() => callApi('/api/entitlements/expire', {}, 'expire')}
          className="btn-secondary text-xs"
        >
          <RefreshCw className="h-3.5 w-3.5" /> Run Expiry Sweep ({entitlements.filter((e) => e.active).length} active)
        </button>
      </div>

      {feedback && (
        <div className="rounded-xl border border-cyan-signal/40 bg-cyan-signal/10 px-4 py-2.5 text-xs text-cyan-signal">
          {feedback}
        </div>
      )}

      {filtered.length === 0 ? (
        <div className="panel-card text-center text-sm text-slate-400">
          No {filter === 'all' ? '' : filter} payment requests found.
        </div>
      ) : (
        <div className="space-y-3">
          {filtered.map((req) => {
            const isDup = dupTrxKeys.has(`${req.method}:${req.transactionId.toUpperCase()}`);
            return (
              <div key={req.id} className="panel-card space-y-3">
                <div className="flex flex-wrap items-start justify-between gap-2">
                  <div>
                    <div className="flex flex-wrap items-center gap-2">
                      <span className="font-semibold text-slate-100">{req.packageName}</span>
                      <span className="rounded bg-console-high px-2 py-0.5 text-xs font-semibold uppercase text-cyan-signal">
                        {req.method} • ৳{req.amountBdt} • {req.durationDays}d
                      </span>
                      {isDup && (
                        <span className="flex items-center gap-1 rounded bg-amber-500/20 px-2 py-0.5 text-xs font-semibold text-amber-300">
                          <AlertTriangle className="h-3 w-3" /> Duplicate TrxID warning
                        </span>
                      )}
                    </div>
                    <div className="mt-1 font-mono text-xs text-slate-300">
                      TrxID: <strong className="text-white">{req.transactionId}</strong> &bull; Sender: {req.senderNumber}
                    </div>
                    <div className="text-xs text-slate-400">
                      User: {req.userEmail || req.userId} &bull; Submitted {req.createdAtMs ? new Date(req.createdAtMs).toLocaleString() : '—'}
                    </div>
                    {req.note && <div className="mt-1 text-xs italic text-slate-300">Note: {req.note}</div>}
                  </div>
                  <span
                    className={`flex items-center gap-1 rounded-lg px-2.5 py-1 text-xs font-semibold uppercase ${
                      req.status === 'approved'
                        ? 'bg-emerald-500/15 text-emerald-300'
                        : req.status === 'rejected'
                        ? 'bg-red-500/15 text-red-300'
                        : 'bg-amber-500/15 text-amber-300'
                    }`}
                  >
                    {req.status === 'approved' ? <CheckCircle2 className="h-3.5 w-3.5" /> : req.status === 'rejected' ? <XCircle className="h-3.5 w-3.5" /> : <Clock className="h-3.5 w-3.5" />}
                    {req.status}
                  </span>
                </div>

                {req.status === 'pending' ? (
                  <div className="flex flex-wrap items-center gap-2 pt-1">
                    <input
                      className="input-field flex-1 min-w-[200px] text-xs"
                      placeholder="Optional admin note (e.g. verified in merchant app)"
                      value={notes[req.id] || ''}
                      onChange={(e) => setNotes((prev) => ({ ...prev, [req.id]: e.target.value }))}
                    />
                    <button
                      disabled={busyId === req.id}
                      onClick={() => callApi('/api/payments/approve', { requestId: req.id, adminNote: notes[req.id] || '' }, req.id)}
                      className="btn-primary text-xs"
                    >
                      <CheckCircle2 className="h-3.5 w-3.5" /> Verify &amp; Approve
                    </button>
                    <button
                      disabled={busyId === req.id}
                      onClick={() => callApi('/api/payments/reject', { requestId: req.id, adminNote: notes[req.id] || '' }, req.id)}
                      className="btn-secondary text-xs text-red-300"
                    >
                      <XCircle className="h-3.5 w-3.5" /> Reject
                    </button>
                  </div>
                ) : (
                  <div className="text-xs text-slate-400">
                    {req.adminNote && <span>Admin note: {req.adminNote}. </span>}
                    {req.activatedExpiresAtMs > 0 && (
                      <span>Expires: {new Date(req.activatedExpiresAtMs).toLocaleString()}</span>
                    )}
                  </div>
                )}
              </div>
            );
          })}
        </div>
      )}
    </div>
  );
}
