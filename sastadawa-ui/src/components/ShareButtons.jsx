import { useState } from 'react'
import { FiAlertCircle, FiCheckCircle, FiX } from 'react-icons/fi'
import { FaFilePdf, FaWhatsapp } from 'react-icons/fa'
import { api, errorMessage } from '../api.js'
import { quantityText } from './SavingsTable.jsx'

/** Report actions in their familiar brand look: PDF (red), Gmail (four-colour M), WhatsApp (green). */

const base = 'inline-flex h-10 items-center gap-2 rounded-xl px-4 text-sm font-bold'
const off = 'cursor-not-allowed opacity-50'

export function PdfButton({ id, enabled = true, label = 'PDF' }) {
  const cls = `${base} border border-slate-300 bg-white text-slate-800 shadow-sm hover:bg-red-50`
  const icon = <FaFilePdf className="text-[18px] text-[#E2231A]" aria-hidden />
  if (!enabled) return <span className={`${cls} ${off}`} aria-disabled="true">{icon} {label}</span>
  return (
    <a href={api.pdfUrl(id)} download={`sastadawa-report-${id}.pdf`} className={cls}>
      {icon} {label}
    </a>
  )
}

export function EmailButton({ open, onClick, enabled = true }) {
  const cls = `${base} border border-slate-300 bg-white pl-3 text-slate-800 shadow-sm hover:bg-slate-50`
  if (!enabled) return <span className={`${cls} ${off}`} aria-disabled="true"><GmailLogo /> Email</span>
  return (
    <button type="button" onClick={onClick} aria-expanded={open} className={cls}>
      <GmailLogo /> Email
    </button>
  )
}

/** WhatsApp green with the white WhatsApp mark. onClick may send the PDF itself on phones (see Result). */
export function WhatsAppButton({ result, enabled = true, onClick }) {
  const cls = `${base} bg-[#25D366] pl-3 text-white shadow-sm hover:bg-[#1EBE5A]`
  const icon = <FaWhatsapp className="text-[20px]" aria-hidden />
  if (!enabled) return <span className={`${cls} ${off}`} aria-disabled="true">{icon} WhatsApp</span>
  return (
    <a href={`https://wa.me/?text=${encodeURIComponent(whatsAppText(result))}`} onClick={onClick} target="_blank" rel="noreferrer" className={cls}>
      {icon} WhatsApp
    </a>
  )
}

/** The four-colour Gmail "M" (the report is sent through Gmail). */
export function GmailLogo() {
  return (
    <svg width="22" height="17" viewBox="52 42 88 66" aria-hidden>
      <path fill="#4285f4" d="M58 108h14V74L52 59v43c0 3.32 2.69 6 6 6" />
      <path fill="#34a853" d="M120 108h14c3.32 0 6-2.69 6-6V59l-20 15" />
      <path fill="#fbbc04" d="M120 48v26l20-15v-8c0-7.42-8.47-11.65-14.4-7.2" />
      <path fill="#ea4335" d="M72 74V48l24 18 24-18v26L96 92" />
      <path fill="#c5221f" d="M52 51v8l20 15V48l-5.6-4.2c-5.94-4.45-14.4-.22-14.4 7.2" />
    </svg>
  )
}

/** WhatsApp message with *bold* formatting: total saving, each medicine, and the safety note. */
export function whatsAppText(r) {
  const n = (v) => '₹' + Number(v).toLocaleString('en-IN', { maximumFractionDigits: 2 })
  const lines = r.items.map((i) =>
    i.matched && !i.compared
      ? `• ${i.prescribed} → ${i.generic}: *${n(i.genericCost)}*${quantityText(i) ? ` (${quantityText(i)})` : ''}`
      : i.matched
      ? `• ${i.prescribed} → ${i.generic}: ~${n(i.brandCost)}~ *${n(i.genericCost)}* (save ${i.savingPercent}%${quantityText(i) ? `, ${quantityText(i)}` : ''})`
      : `• ${i.prescribed}: no generic found, keep as prescribed`,
  )
  const head =
    r.matchedCount > 0
      ? `I can save *${n(r.totalSaving)} (${r.savingPercent}%)* on my prescription with Jan Aushadhi generics with the same salt, strength and form:`
      : 'None of my medicines has a Jan Aushadhi generic with the same salt, strength and form in the catalog:'
  return [
    `*SastaDawa AI · Medicine savings report*`,
    `Report ${r.scanId}${r.doctor ? ` · ${r.doctor}` : ''}`,
    '',
    head,
    '',
    ...lines,
    '',
    r.matchedCount > 0 ? `*Total:* ${n(r.brandTotal)} → *${n(r.genericTotal)}*` : null,
    '⚠️ Confirm with your doctor or pharmacist before switching.',
  ]
    .filter((l) => l !== null)
    .join('\n')
}

export function EmailStatus({ r }) {
  if (!r.email || r.emailStatus === 'skipped') return null
  const map = {
    sent: ['border-violet-200 bg-violet-50 text-violet-800', <FiCheckCircle key="i" />, `Report emailed to ${r.email}`],
    failed: ['border-red-200 bg-red-50 text-red-700', <FiAlertCircle key="i" />, `The email to ${r.email} could not be sent. Download the PDF instead.`],
    not_configured: ['border-slate-200 bg-white text-slate-600', <FiAlertCircle key="i" />, 'Email is not set up on the server (GMAIL_USER / GMAIL_APP_PASSWORD). Download the PDF instead.'],
  }
  const [cls, icon, text] = map[r.emailStatus] ?? map.failed
  return (
    <p className={`flex items-center gap-2 rounded-xl border px-4 py-2.5 text-sm ${cls}`}>
      {icon} {text}
    </p>
  )
}

export function EmailForm({ id, initial, onSent, onClose }) {
  const [email, setEmail] = useState(initial || localStorage.getItem('sastadawa.email') || '')
  const [busy, setBusy] = useState(false)
  const [error, setError] = useState('')
  const submit = async (e) => {
    e.preventDefault()
    setBusy(true)
    setError('')
    try {
      const updated = await api.emailReport(id, email.trim())
      localStorage.setItem('sastadawa.email', email.trim())
      onSent(updated)
    } catch (err) {
      setError(errorMessage(err))
    } finally {
      setBusy(false)
    }
  }
  return (
    <form onSubmit={submit} className="animate-fade-up rounded-2xl border border-blue-200 bg-blue-50 p-4">
      <div className="flex items-center justify-between">
        <label htmlFor={`send-email-${id}`} className="flex items-center gap-2 text-sm font-semibold text-blue-900">
          <GmailLogo /> Send the PDF report to
        </label>
        <button type="button" onClick={onClose} aria-label="Close" className="rounded p-1 text-blue-900 hover:bg-blue-100">
          <FiX />
        </button>
      </div>
      <div className="mt-2 flex flex-wrap gap-2">
        <input
          id={`send-email-${id}`}
          type="email"
          required
          value={email}
          onChange={(e) => setEmail(e.target.value)}
          placeholder="you@example.com"
          className="h-11 min-w-0 flex-1 rounded-xl border border-blue-200 bg-white px-3 outline-none focus:ring-2 focus:ring-blue-200"
        />
        <button disabled={busy} className="h-11 rounded-xl bg-blue-700 px-4 text-sm font-bold text-white hover:bg-blue-800 disabled:opacity-60">
          {busy ? 'Sending…' : 'Send'}
        </button>
      </div>
      {error && <p className="mt-2 text-sm text-red-700">{error}</p>}
    </form>
  )
}
