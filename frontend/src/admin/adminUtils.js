export function formatDate(value) {
  if (!value) return '—'
  const date = new Date(value)
  if (Number.isNaN(date.getTime())) return '—'
  return new Intl.DateTimeFormat(undefined, { dateStyle: 'medium', timeStyle: 'short' }).format(date)
}

export function statusTone(status) {
  const value = String(status || '').toUpperCase()
  if (['ACTIVE', 'SENT', 'PROCESSED', 'VERIFIED', 'COMPLETED', 'AVAILABLE'].includes(value)) return 'success'
  if (['PENDING', 'PROCESSING', 'AWAITING_FOLLOW', 'EXPIRING'].includes(value)) return 'warning'
  if (['FAILED', 'ERROR', 'SUSPENDED', 'EXPIRED', 'UNKNOWN'].includes(value)) return 'danger'
  return 'neutral'
}
