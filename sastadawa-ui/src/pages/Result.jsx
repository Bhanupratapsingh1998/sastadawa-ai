import { useEffect, useMemo, useRef, useState } from 'react'
import { Link, useNavigate, useParams } from 'react-router-dom'
import { FiAlertCircle, FiBarChart2, FiCheck, FiCheckCircle, FiDownload, FiInfo, FiMapPin, FiShield, FiX } from 'react-icons/fi'
import { FaWhatsapp } from 'react-icons/fa'
import { StepsPanel } from '../components/StepCard.jsx'
import PrescriptionCard from '../components/PrescriptionCard.jsx'
import SavingsTable, { quantityText } from '../components/SavingsTable.jsx'
import NearbyKendras from '../components/NearbyKendras.jsx'
import { api, currentScan, errorMessage } from '../api.js'
import { DISCLAIMER, rupees } from '../format.js'

const TABS = [
  { id: 'prices', label: 'Price comparison', icon: FiBarChart2 },
  { id: 'buy', label: 'Buy near you', icon: FiMapPin },
  { id: 'safe', label: 'Why it’s safe', icon: FiShield },
]

export default function Result() {
  const { id } = useParams()
  const navigate = useNavigate()
  const [r, setR] = useState(null)
  const [error, setError] = useState('')
  const [emailOpen, setEmailOpen] = useState(false)
  // ?tab=buy opens the Buy near you tab (link from the chat)
  const [tab, setTab] = useState(() => (new URLSearchParams(window.location.search).get('tab') === 'buy' ? 'buy' : 'prices'))
  const tabsRef = useRef(null)
  const openTab = (t) => {
    setTab(t)
    tabsRef.current?.scrollIntoView({ behavior: 'smooth', block: 'start' })
  }

  useEffect(() => {
    api
      .result(id)
      .then((res) => {
        if (res.status === 'done') {
          setR(res.result)
          currentScan.set(id)
        }
        else if (res.status === 'running') navigate(`/processing/${id}`, { replace: true })
        else setError(res.message)
      })
      .catch((err) => {
        if (currentScan.get() === id) currentScan.clear()
        setError(errorMessage(err, 'This scan was not found.'))
      })
  }, [id, navigate])

  // Fetch the PDF ahead of time on devices that can share files, so the tap shares it instantly
  const [pdfFile, setPdfFile] = useState(null)
  useEffect(() => {
    if (!r || !navigator.canShare) return
    const probe = new File([''], 'probe.pdf', { type: 'application/pdf' })
    if (!navigator.canShare({ files: [probe] })) return
    fetch(api.pdfUrl(id))
      .then((res) => res.blob())
      .then((blob) => setPdfFile(new File([blob], `sastadawa-report-${id}.pdf`, { type: 'application/pdf' })))
      .catch(() => {})
  }, [r, id])

  const steps = useMemo(() => Object.fromEntries((r?.steps ?? []).map((s) => [s.index, s])), [r])

  if (error)
    return (
      <div className="mx-auto max-w-lg rounded-2xl border border-red-200 bg-red-50 p-6 text-red-800">
        <p className="font-semibold">{error}</p>
        <Link to="/" className="mt-3 inline-block font-semibold text-brand underline">
          Start a new scan
        </Link>
      </div>
    )
  if (!r) return <p className="py-20 text-center text-slate-500">Loading the savings report…</p>

  const shareText = whatsAppText(r)

  // On phones that can share files (Android Chrome, iOS Safari), send the PDF itself to WhatsApp with the text.
  // Everywhere else the link opens WhatsApp with the text only.
  const shareOnWhatsApp = (e) => {
    if (!pdfFile) return
    e.preventDefault()
    navigator.share({ files: [pdfFile], text: shareText }).catch((err) => {
      if (err?.name !== 'AbortError') window.open(`https://wa.me/?text=${encodeURIComponent(shareText)}`, '_blank')
    })
  }

  return (
    <div className="grid grid-cols-1 gap-6 lg:grid-cols-[380px_minmax(0,1fr)]">
      <div className="order-2 flex min-w-0 flex-col gap-5 lg:order-1">
        <PrescriptionCard scanId={r.scanId} doctor={r.doctor} date={r.prescriptionDate} items={r.items} />
        <StepsPanel steps={steps} elapsedMs={r.elapsedMs} finished extractedJson={r.extractedJson} />
      </div>

      <div className="order-1 flex min-w-0 flex-col gap-5 lg:order-2">
        <div className="flex flex-wrap items-start justify-between gap-4">
          <div>
            <h1 className="text-2xl font-extrabold tracking-tight sm:text-[28px]">Savings report</h1>
            <p className="mt-0.5 text-slate-600">
              {r.matchedCount} of {r.items.length} medicine{r.items.length === 1 ? '' : 's'} matched to Jan Aushadhi generics with the same salt, strength and form
            </p>
          </div>
          <div className="flex flex-wrap gap-2.5">
            <a
              href={api.pdfUrl(id)}
              download={`sastadawa-report-${id}.pdf`}
              className="flex items-center gap-2 h-11 rounded-xl bg-brand px-4 text-sm font-bold text-white hover:bg-brand-dark"
            >
              <FiDownload aria-hidden className="text-base" /> Download PDF
            </a>
            <button
              type="button"
              onClick={() => setEmailOpen((o) => !o)}
              aria-expanded={emailOpen}
              className="flex h-11 items-center gap-2.5 rounded-xl border border-slate-300 bg-white pl-3 pr-4 text-sm font-bold text-slate-800 shadow-sm hover:bg-slate-50"
            >
              <GmailLogo />
              Email
            </button>
            <a
              href={`https://wa.me/?text=${encodeURIComponent(shareText)}`}
              onClick={shareOnWhatsApp}
              target="_blank"
              rel="noreferrer"
              className="flex items-center gap-2 h-11 rounded-xl bg-[#128C7E] pl-2 pr-4 text-sm font-bold text-white hover:bg-[#0e7266]"
            >
              <span className="flex h-7 w-7 items-center justify-center rounded-full bg-white text-[#25D366]" aria-hidden>
                <FaWhatsapp className="text-[17px]" />
              </span>
              WhatsApp
            </a>
            {r.matchedCount > 0 && (
              <a
                href="#buy-nearby"
                onClick={(e) => {
                  e.preventDefault()
                  openTab('buy')
                }}
                className="flex h-11 items-center gap-2 rounded-xl border border-teal-300 bg-brand-soft px-4 text-sm font-bold text-teal-900 hover:bg-teal-100"
              >
                <FiMapPin aria-hidden className="text-base" /> Find Kendra
              </a>
            )}
          </div>
        </div>

        {emailOpen && <EmailForm id={id} initial={r.email} onSent={(nr) => { setR(nr); setEmailOpen(false) }} onClose={() => setEmailOpen(false)} />}
        <EmailStatus r={r} />

        <div className="grid grid-cols-2 gap-4 xl:grid-cols-4">
          <Stat label="Branded total" value={rupees(r.brandTotal)} sub="for the full course" valueClass="text-red-600" />
          <Stat label="Generic total" value={rupees(r.genericTotal)} sub="Jan Aushadhi, same course" valueClass="text-emerald-600" />
          <div className="rounded-2xl bg-brand p-4 text-white shadow-sm">
            <div className="text-sm font-medium text-teal-100">You save</div>
            <div className="mt-1 text-[28px] font-extrabold leading-tight">{rupees(r.totalSaving)}</div>
            <div className="text-xs text-teal-100">on this prescription</div>
          </div>
          <div className="rounded-2xl border border-slate-200 bg-white p-4 shadow-sm">
            <div className="text-sm font-medium text-slate-500">Savings</div>
            <div className="mt-1 text-[28px] font-extrabold leading-tight">{r.savingPercent}%</div>
            <div className="mt-2 h-1.5 rounded-full bg-slate-200">
              <div className="h-full rounded-full bg-brand" style={{ width: `${r.savingPercent}%` }} />
            </div>
          </div>
        </div>

        {r.items.some((i) => i.matched && !i.compared) && (
          <p className="rounded-xl border border-slate-200 bg-white px-4 py-3 text-sm text-slate-600">
            {(() => {
              const n = r.items.filter((i) => i.matched && !i.compared).length
              return n === 1
                ? '1 medicine has a Jan Aushadhi generic, but its brand price isn’t in our catalog yet, so it isn’t counted in the totals.'
                : `${n} medicines have a Jan Aushadhi generic, but their brand prices aren’t in our catalog yet, so they aren’t counted in the totals.`
            })()}
          </p>
        )}

        {r.matchedCount === 0 && (
          <p className="rounded-xl border border-slate-200 bg-white px-4 py-3 text-sm text-slate-600">
            None of these medicines is on the Jan Aushadhi list with the same salt, strength and form, so there is no saving to show. Keep the prescribed medicines.
          </p>
        )}

        <div ref={tabsRef} className="scroll-mt-24">
          <div role="tablist" aria-label="Report sections" className="flex gap-1 overflow-x-auto rounded-xl bg-slate-100 p-1">
            {TABS.map((t) => (
              <button
                key={t.id}
                type="button"
                role="tab"
                id={`tab-${t.id}`}
                aria-selected={tab === t.id}
                aria-controls={`panel-${t.id}`}
                onClick={() => setTab(t.id)}
                className={`flex flex-1 items-center justify-center gap-2 whitespace-nowrap rounded-lg px-4 py-2.5 text-sm font-semibold transition-colors ${
                  tab === t.id ? 'bg-white text-ink shadow-sm' : 'text-slate-600 hover:text-ink'
                }`}
              >
                <t.icon aria-hidden className={tab === t.id ? 'text-brand' : ''} />
                {t.label}
              </button>
            ))}
          </div>

          <div role="tabpanel" id={`panel-${tab}`} aria-labelledby={`tab-${tab}`} className="mt-4">
            {tab === 'prices' && <SavingsTable result={r} />}
            {tab === 'buy' && <NearbyKendras items={r.items} />}
            {tab === 'safe' && <WhySafe r={r} />}
          </div>
        </div>

        <p className="flex items-start gap-2 rounded-xl border border-amber-200 bg-amber-50 px-4 py-3 text-sm text-amber-800">
          <FiAlertCircle className="mt-0.5 shrink-0" aria-hidden />
          <span>{DISCLAIMER} Generic prices and drug codes come from the official Jan Aushadhi Product & MRP List.</span>
        </p>
      </div>
    </div>
  )
}

/**
 * What the app actually checked for every suggested generic (✓), and what it relies on / leaves to the
 * pharmacist (i). Worded to claim no more than the app verifies.
 */
function WhySafe({ r }) {
  const formNotWritten = r.items.filter((i) => i.matched && !i.formWritten).length
  const checks = [
    ['Same salt', 'the active ingredient is identical'],
    ['Same strength', '40 mg stays 40 mg, never a different dose'],
    ['Same dosage form', 'tablet for tablet, capsule for capsule, syrup for syrup'],
    ['Same release type', 'plain stays plain; SR / ER stays extended-release; DR stays delayed-release'],
    ['Official price list', 'generic name, price and drug code come from the official Jan Aushadhi Product & MRP List'],
  ]
  return (
    <section className="rounded-2xl border border-slate-200 bg-white p-5 shadow-sm">
      <h2 className="flex items-center gap-2 text-base font-bold">
        <FiShield className="text-brand" aria-hidden /> Why you can trust these suggestions
      </h2>

      <ul className="mt-4 grid gap-x-6 gap-y-3 sm:grid-cols-2">
        {checks.map(([title, text]) => (
          <li key={title} className="flex gap-2.5 text-sm">
            <span className="mt-0.5 flex h-5 w-5 shrink-0 items-center justify-center rounded-full bg-emerald-500 text-white">
              <FiCheck strokeWidth={3} className="text-xs" aria-hidden />
            </span>
            <span>
              <b>{title}</b> <span className="text-slate-600">— {text}</span>
            </span>
          </li>
        ))}
        <li className="flex gap-2.5 text-sm">
          <FiInfo className="mt-0.5 shrink-0 text-lg text-blue-600" aria-hidden />
          <span>
            <b>Jan Aushadhi quality</b>{' '}
            <span className="text-slate-600">
              — PMBI, which runs the scheme, states that it buys only from WHO-GMP certified makers and tests every batch in
              NABL-accredited labs.
            </span>
          </span>
        </li>
        <li className="flex gap-2.5 text-sm">
          <FiInfo className="mt-0.5 shrink-0 text-lg text-blue-600" aria-hidden />
          <span>
            <b>At the counter</b>{' '}
            <span className="text-slate-600">— check the expiry date on the strip; your doctor or pharmacist confirms the switch.</span>
          </span>
        </li>
      </ul>
      {formNotWritten > 0 && (
        <p className="mt-3 rounded-lg bg-amber-50 px-3 py-2 text-xs text-amber-800">
          {formNotWritten} medicine{formNotWritten === 1 ? '' : 's'} on this prescription {formNotWritten === 1 ? "doesn't" : "don't"} say
          tablet, capsule or syrup, so the form was assumed from the catalog. Please confirm it with your pharmacist.
        </p>
      )}
    </section>
  )
}

/** WhatsApp message with *bold* formatting: total saving, each medicine, and the safety note. */
function whatsAppText(r) {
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

/** The four-colour Gmail "M" (the report is sent through Gmail). */
function GmailLogo() {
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

function Stat({ label, value, sub, valueClass }) {
  return (
    <div className="rounded-2xl border border-slate-200 bg-white p-4 shadow-sm">
      <div className="text-sm font-medium text-slate-500">{label}</div>
      <div className={`mt-1 text-[28px] font-extrabold leading-tight ${valueClass}`}>{value}</div>
      <div className="text-xs text-slate-500">{sub}</div>
    </div>
  )
}

function EmailStatus({ r }) {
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

function EmailForm({ id, initial, onSent, onClose }) {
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
        <label htmlFor="send-email" className="text-sm font-semibold text-blue-900">
          Send the PDF report to
        </label>
        <button type="button" onClick={onClose} aria-label="Close" className="rounded p-1 text-blue-900 hover:bg-blue-100">
          <FiX />
        </button>
      </div>
      <div className="mt-2 flex flex-wrap gap-2">
        <input
          id="send-email"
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
