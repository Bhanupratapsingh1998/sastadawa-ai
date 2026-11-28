/** ₹ amount with Indian digit grouping; whole rupees show without decimals. */
export function rupees(value) {
  const n = Number(value ?? 0)
  const paise = Math.round(n * 100) % 100 !== 0
  // ₹850 stays ₹850; ₹142.5 shows as ₹142.50
  return '₹' + n.toLocaleString('en-IN', { minimumFractionDigits: paise ? 2 : 0, maximumFractionDigits: 2 })
}

export function seconds(ms) {
  return `${(Math.max(0, ms) / 1000).toFixed(1)}s`
}

export function shortDate(iso) {
  if (!iso) return ''
  return new Date(iso).toLocaleDateString('en-IN', { day: 'numeric', month: 'short', year: 'numeric' })
}

export function shortTime(iso) {
  if (!iso) return ''
  return new Date(iso).toLocaleTimeString('en-IN', { hour: '2-digit', minute: '2-digit' })
}

export function pct(part, whole) {
  const w = Number(whole)
  return w > 0 ? Math.round((Number(part) * 100) / w) : 0
}

export const DISCLAIMER = 'Generics have the same salt, strength, dosage form and release type. Confirm with your doctor or pharmacist before switching.'
