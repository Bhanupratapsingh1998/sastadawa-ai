import { useEffect, useMemo, useState } from 'react'
import { Link } from 'react-router-dom'
import { FiCalendar, FiDownload, FiFileText, FiRepeat, FiSearch, FiTrash2 } from 'react-icons/fi'
import { api, currentScan, errorMessage } from '../api.js'
import { rupees, shortDate, shortTime } from '../format.js'

/**
 * Saved savings reports, one per unique prescription (same doctor, date and medicines), grouped by the
 * date written on the prescription. Rescanning the same prescription updates its entry.
 */
export default function Reports() {
  const [entries, setEntries] = useState(null)
  const [error, setError] = useState('')
  const [q, setQ] = useState('')

  const load = () =>
    api
      .reports()
      .then(setEntries)
      .catch((e) => setError(errorMessage(e)))

  useEffect(() => {
    load()
  }, [])

  const groups = useMemo(() => {
    const query = q.trim().toLowerCase()
    const list = (entries ?? []).filter(
      (e) =>
        !query ||
        e.result.scanId.toLowerCase().includes(query) ||
        (e.result.doctor ?? '').toLowerCase().includes(query) ||
        e.result.items.some((i) => `${i.prescribed} ${i.generic ?? ''} ${i.salt ?? ''}`.toLowerCase().includes(query)),
    )
    const byDay = new Map()
    for (const e of list) {
      if (!byDay.has(e.prescriptionDay)) byDay.set(e.prescriptionDay, [])
      byDay.get(e.prescriptionDay).push(e)
    }
    return [...byDay.entries()] // already sorted newest prescription date first by the server
  }, [entries, q])

  const remove = async (e) => {
    if (!confirm(`Delete report #${e.result.scanId}? This cannot be undone.`)) return
    try {
      await api.deleteReport(e.result.scanId)
      if (currentScan.get() === e.result.scanId) currentScan.clear()
      load()
    } catch (err) {
      setError(errorMessage(err))
    }
  }

  const totalSaved = (entries ?? []).reduce((s, e) => s + Number(e.result.totalSaving), 0)

  return (
    <div className="mx-auto max-w-5xl">
      <div className="flex flex-wrap items-end justify-between gap-4">
        <div>
          <h1 className="text-2xl font-extrabold tracking-tight sm:text-[28px]">Reports</h1>
          <p className="mt-0.5 text-slate-600">
            One report per prescription, grouped by prescription date. Rescanning the same prescription updates its report.
          </p>
        </div>
        {entries?.length > 0 && (
          <div className="rounded-xl bg-brand px-4 py-2.5 text-white">
            <div className="text-xs text-teal-100">
              {entries.length} prescription{entries.length === 1 ? '' : 's'} · total savings found
            </div>
            <div className="text-xl font-extrabold">{rupees(totalSaved)}</div>
          </div>
        )}
      </div>

      {error && <p className="mt-6 rounded-xl bg-red-50 px-4 py-3 text-sm text-red-700">{error}</p>}

      {entries && entries.length > 0 && (
        <div className="relative mt-6">
          <FiSearch className="pointer-events-none absolute left-3.5 top-1/2 -translate-y-1/2 text-slate-400" aria-hidden />
          <label htmlFor="report-search" className="sr-only">
            Search reports
          </label>
          <input
            id="report-search"
            type="search"
            value={q}
            onChange={(e) => setQ(e.target.value)}
            placeholder="Search by doctor, medicine or scan ID"
            className="h-11 w-full rounded-xl border border-slate-300 bg-white pl-10 pr-3 text-sm outline-none focus:border-brand focus:ring-2 focus:ring-teal-100 sm:w-96"
          />
        </div>
      )}

      {entries && entries.length === 0 && (
        <div className="mt-6 rounded-2xl border border-dashed border-slate-300 bg-white p-10 text-center">
          <FiFileText className="mx-auto text-3xl text-slate-400" aria-hidden />
          <p className="mt-3 font-semibold">No reports yet</p>
          <Link to="/" className="mt-3 inline-block rounded-xl bg-brand px-4 py-2.5 text-sm font-bold text-white">
            Scan a prescription
          </Link>
        </div>
      )}

      {entries && entries.length > 0 && groups.length === 0 && (
        <p className="mt-6 text-sm text-slate-500">No reports match “{q}”.</p>
      )}

      {groups.map(([day, list]) => (
        <section key={day} className="mt-7">
          <h2 className="mb-2.5 flex items-center gap-2 text-sm font-bold text-slate-700">
            <FiCalendar className="text-brand" aria-hidden />
            Prescription date: {shortDate(day)}
            <span className="font-normal text-slate-400">
              · {list.length} prescription{list.length === 1 ? '' : 's'}
            </span>
          </h2>
          <ul className="divide-y divide-slate-100 overflow-hidden rounded-2xl border border-slate-200 bg-white shadow-sm">
            {list.map((e) => (
              <ReportRow key={e.key} e={e} onDelete={() => remove(e)} />
            ))}
          </ul>
        </section>
      ))}
    </div>
  )
}

/** Small preview of the uploaded prescription; a document icon for PDFs or when no file was kept. */
function Thumb({ scanId }) {
  const [failed, setFailed] = useState(false)
  return (
    <a
      href={api.fileUrl(scanId)}
      target="_blank"
      rel="noreferrer"
      title="Open uploaded prescription"
      className="flex h-14 w-11 shrink-0 items-center justify-center overflow-hidden rounded-md border border-slate-200 bg-slate-50"
    >
      {failed ? (
        <FiFileText className="text-xl text-slate-400" aria-hidden />
      ) : (
        <img src={api.fileUrl(scanId)} alt="" className="h-full w-full object-cover" onError={() => setFailed(true)} />
      )}
    </a>
  )
}

function ReportRow({ e, onDelete }) {
  const r = e.result
  return (
    <li className="flex flex-wrap items-center gap-4 px-5 py-4">
      <Thumb scanId={r.scanId} />
      <Link to={`/result/${r.scanId}`} className="group min-w-0 flex-1">
        <div className="font-semibold group-hover:underline">
          #{r.scanId} <span className="font-normal text-slate-500">· {r.doctor || 'Doctor not readable'}</span>
        </div>
        <div className="mt-0.5 truncate text-sm text-slate-600">
          {r.items.map((i) => i.prescribed).join(', ')}
        </div>
        <div className="mt-1 flex flex-wrap items-center gap-x-3 gap-y-1 text-xs text-slate-500">
          <span>
            {r.matchedCount} of {r.items.length} matched
          </span>
          <span>
            Scanned {shortDate(e.lastScannedAt)} {shortTime(e.lastScannedAt)}
          </span>
          {e.scanCount > 1 && (
            <span className="inline-flex items-center gap-1 rounded bg-slate-100 px-1.5 py-0.5 font-medium text-slate-600">
              <FiRepeat aria-hidden /> scanned {e.scanCount} times
            </span>
          )}
          {!e.dateFromPrescription && (
            <span className="rounded bg-amber-50 px-1.5 py-0.5 font-medium text-amber-800">date not readable · filed by scan date</span>
          )}
          {r.email && r.emailStatus === 'sent' && <span>emailed to {r.email}</span>}
        </div>
      </Link>
      <div className="text-right">
        <div className="font-bold text-brand">save {rupees(r.totalSaving)}</div>
        <div className="text-xs text-slate-500">{r.savingPercent}% off</div>
      </div>
      <div className="flex gap-2">
        <a
          href={api.pdfUrl(r.scanId)}
          aria-label={`Download PDF for ${r.scanId}`}
          className="flex h-10 w-10 items-center justify-center rounded-lg border border-slate-300 hover:bg-slate-50"
        >
          <FiDownload aria-hidden />
        </a>
        <button
          type="button"
          onClick={onDelete}
          aria-label={`Delete report ${r.scanId}`}
          className="flex h-10 w-10 items-center justify-center rounded-lg border border-slate-300 text-slate-500 hover:border-red-200 hover:bg-red-50 hover:text-red-600"
        >
          <FiTrash2 aria-hidden />
        </button>
      </div>
    </li>
  )
}
