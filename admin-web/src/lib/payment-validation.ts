export interface AuthoritativePackage {
  id: string;
  name: string;
  priceBdt: number;
  durationDays: number;
  removeAds: boolean;
  unlockMultiDest: boolean;
  unlockProThemes: boolean;
  prioritySupport: boolean;
  enabled: boolean;
}

export const DEFAULT_SERVER_PACKAGES: AuthoritativePackage[] = [
  {
    id: 'starter_7d',
    name: 'Weekly Ad-Free',
    priceBdt: 49,
    durationDays: 7,
    removeAds: true,
    unlockMultiDest: false,
    unlockProThemes: true,
    prioritySupport: false,
    enabled: true,
  },
  {
    id: 'pro_30d',
    name: 'Studio Pro Monthly',
    priceBdt: 149,
    durationDays: 30,
    removeAds: true,
    unlockMultiDest: true,
    unlockProThemes: true,
    prioritySupport: true,
    enabled: true,
  },
  {
    id: 'pro_365d',
    name: 'Creator Annual',
    priceBdt: 1199,
    durationDays: 365,
    removeAds: true,
    unlockMultiDest: true,
    unlockProThemes: true,
    prioritySupport: true,
    enabled: true,
  },
];

const ID_RE = /^[A-Za-z0-9_.-]{1,128}$/;

export function validatePaymentActionBody(
  input: unknown,
): { ok: true; data: { requestId: string; adminNote: string } } | { ok: false; error: string } {
  if (!input || typeof input !== 'object') {
    return { ok: false, error: 'Request body must be a JSON object.' };
  }
  const obj = input as Record<string, unknown>;
  const requestId = typeof obj.requestId === 'string' ? obj.requestId.trim() : '';
  if (!ID_RE.test(requestId)) {
    return { ok: false, error: 'Invalid payment requestId.' };
  }
  const adminNote = typeof obj.adminNote === 'string' ? obj.adminNote.trim().slice(0, 400) : '';
  return { ok: true, data: { requestId, adminNote } };
}

export function isValidPaymentMethod(val: unknown): val is 'bkash' | 'nagad' | 'rocket' {
  return val === 'bkash' || val === 'nagad' || val === 'rocket';
}

export function normalizeTrxId(raw: unknown): string {
  if (typeof raw !== 'string') return '';
  return raw.toUpperCase().replace(/[^A-Z0-9]/g, '').trim();
}

/**
 * Computes exact server-side entitlement start & expiry timestamps.
 * If the user currently has an active entitlement, stacks the purchased duration
 * cleanly on top of the existing expiry; otherwise starts from server `nowMs`.
 */
export function computeStackedExpiryMs(
  nowMs: number,
  existingActive: boolean,
  existingExpiresAtMs: number,
  durationDays: number,
): { baseMs: number; expiresAtMs: number } {
  const safeDays = Math.max(1, Math.min(3650, Math.floor(durationDays)));
  const durationMs = safeDays * 86_400_000;
  const stillActive = existingActive && existingExpiresAtMs > nowMs;
  const baseMs = stillActive ? existingExpiresAtMs : nowMs;
  return {
    baseMs,
    expiresAtMs: baseMs + durationMs,
  };
}

export function isEntitlementExpiredAt(active: boolean, expiresAtMs: number, nowMs: number): boolean {
  return active && (expiresAtMs <= 0 || expiresAtMs <= nowMs);
}

export function resolveAuthoritativePackage(
  packageId: string,
  configuredItems: unknown,
): AuthoritativePackage | null {
  const list = Array.isArray(configuredItems) && configuredItems.length > 0
    ? configuredItems
    : DEFAULT_SERVER_PACKAGES;

  for (const item of list) {
    if (!item || typeof item !== 'object') continue;
    const m = item as Record<string, unknown>;
    if (String(m.id || '').trim() !== packageId) continue;
    const durationDays = Number(m.durationDays || 0);
    const priceBdt = Number(m.priceBdt || 0);
    const name = String(m.name || '').trim();
    if (!name || !Number.isFinite(durationDays) || durationDays <= 0 || !Number.isFinite(priceBdt) || priceBdt <= 0) {
      return null;
    }
    return {
      id: packageId,
      name: name.slice(0, 80),
      priceBdt: Math.floor(priceBdt),
      durationDays: Math.floor(durationDays),
      removeAds: m.removeAds !== false,
      unlockMultiDest: Boolean(m.unlockMultiDest),
      unlockProThemes: m.unlockProThemes !== false,
      prioritySupport: Boolean(m.prioritySupport),
      enabled: m.enabled !== false,
    };
  }
  return null;
}
