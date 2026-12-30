export const FCM_TOPICS = ['all_users', 'announcements', 'maintenance', 'updates'] as const;
export type FcmTopic = (typeof FCM_TOPICS)[number];

export const FCM_MESSAGE_TYPES = ['announcement', 'maintenance'] as const;
export type FcmMessageType = (typeof FCM_MESSAGE_TYPES)[number];

export const FCM_PRIORITIES = ['normal', 'high'] as const;
export type FcmPriority = (typeof FCM_PRIORITIES)[number];

export interface ValidatedFcmRequest {
  type: FcmMessageType;
  topic: FcmTopic;
  title: string;
  body: string;
  eta: string;
  actionUrl: string;
  priority: FcmPriority;
  dryRun: boolean;
  alsoUpdateBanner: boolean;
}

const CONTROL_CHARS_RE = /[\u0000-\u0008\u000B\u000C\u000E-\u001F\u007F]/g;

function cleanText(raw: unknown, maxLen: number): string {
  if (typeof raw !== 'string') return '';
  return raw.replace(CONTROL_CHARS_RE, '').trim().slice(0, maxLen);
}

export function validateHttpsUrl(raw: unknown, maxLen = 500): { ok: true; value: string } | { ok: false; error: string } {
  if (raw === undefined || raw === null || raw === '') {
    return { ok: true, value: '' };
  }
  if (typeof raw !== 'string') {
    return { ok: false, error: 'Action URL must be a string.' };
  }
  const trimmed = raw.trim();
  if (!trimmed) return { ok: true, value: '' };
  if (trimmed.length > maxLen) {
    return { ok: false, error: `Action URL exceeds ${maxLen} characters.` };
  }
  try {
    const parsed = new URL(trimmed);
    if (parsed.protocol !== 'https:') {
      return { ok: false, error: 'Action URL must use https:// only.' };
    }
    if (parsed.username || parsed.password) {
      return { ok: false, error: 'Action URL cannot contain embedded credentials.' };
    }
    return { ok: true, value: parsed.toString() };
  } catch {
    return { ok: false, error: 'Action URL is not a valid URL.' };
  }
}

export function validateFcmPayload(
  input: unknown,
): { ok: true; data: ValidatedFcmRequest } | { ok: false; error: string } {
  if (!input || typeof input !== 'object' || Array.isArray(input)) {
    return { ok: false, error: 'Invalid JSON payload.' };
  }
  const record = input as Record<string, unknown>;

  const type = record.type;
  if (typeof type !== 'string' || !(FCM_MESSAGE_TYPES as readonly string[]).includes(type)) {
    return { ok: false, error: 'Message type must be "announcement" or "maintenance".' };
  }

  const topic = record.topic;
  if (typeof topic !== 'string' || !(FCM_TOPICS as readonly string[]).includes(topic)) {
    return { ok: false, error: 'Target topic is not allowlisted.' };
  }

  const title = cleanText(record.title, 120);
  if (title.length < 2) {
    return { ok: false, error: 'Title must be between 2 and 120 characters.' };
  }

  const body = cleanText(record.body, 500);
  if (body.length < 3) {
    return { ok: false, error: 'Message body must be between 3 and 500 characters.' };
  }

  const eta = cleanText(record.eta, 80);

  const urlCheck = validateHttpsUrl(record.actionUrl, 500);
  if (!urlCheck.ok) {
    return { ok: false, error: urlCheck.error };
  }

  const rawPriority = record.priority ?? (type === 'maintenance' ? 'high' : 'normal');
  if (typeof rawPriority !== 'string' || !(FCM_PRIORITIES as readonly string[]).includes(rawPriority)) {
    return { ok: false, error: 'Priority must be "normal" or "high".' };
  }

  const dryRun = Boolean(record.dryRun);
  const alsoUpdateBanner = Boolean(record.alsoUpdateBanner);

  return {
    ok: true,
    data: {
      type: type as FcmMessageType,
      topic: topic as FcmTopic,
      title,
      body,
      eta,
      actionUrl: urlCheck.value,
      priority: rawPriority as FcmPriority,
      dryRun,
      alsoUpdateBanner,
    },
  };
}
