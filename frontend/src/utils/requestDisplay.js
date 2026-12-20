const STATUS_LABELS = {
  PENDING: 'BGV to be Initiated',
  APPROVED: 'BGV Initiated',
  ON_HOLD: 'BGV Stopped',
  REJECTED: 'BGV Cannot Be Initiated',
  Pending: 'BGV to be Initiated',
  Approved: 'BGV Initiated',
  'On Hold': 'BGV Stopped',
  Rejected: 'BGV Cannot Be Initiated'
};

export function statusLabelForUi(status) {
  if (!status) return '';
  return STATUS_LABELS[status] || status;
}

export function toStatusClassKey(label) {
  if (!label) return 'unknown';
  return String(label)
    .trim()
    .toLowerCase()
    .replace(/[^a-z0-9]+/g, '-')
    .replace(/(^-|-$)/g, '');
}

export function parseDateValue(raw) {
  // Older records may contain epoch seconds, milliseconds, or date strings.
  if (raw == null || raw === '') return null;

  if (typeof raw === 'number') {
    if (raw <= 0) return null;
    const epochMillis = raw < 1000000000000 ? raw * 1000 : raw;
    const date = new Date(epochMillis);
    return Number.isNaN(date.getTime()) ? null : date;
  }

  if (typeof raw === 'string') {
    const trimmed = raw.trim();
    if (!trimmed) return null;
    if (/^\d+$/.test(trimmed)) {
      const numericValue = Number(trimmed);
      if (!Number.isFinite(numericValue) || numericValue <= 0) return null;
      const epochMillis = numericValue < 1000000000000 ? numericValue * 1000 : numericValue;
      const date = new Date(epochMillis);
      return Number.isNaN(date.getTime()) ? null : date;
    }
    const date = new Date(trimmed);
    return Number.isNaN(date.getTime()) ? null : date;
  }

  const date = new Date(raw);
  return Number.isNaN(date.getTime()) ? null : date;
}

export function parseRequestDate(request) {
  const raw = request?.requestSubmittedOn || request?.submittedDate;
  if (!raw) return null;
  const parsed = new Date(raw);
  return Number.isNaN(parsed.getTime()) ? null : parsed;
}

export function parseUpdatedAt(request) {
  return parseDateValue(request?.updatedAt);
}
