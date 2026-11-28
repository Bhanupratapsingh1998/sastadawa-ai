import { useEffect, useRef, useState } from 'react'
import { FiExternalLink, FiSearch, FiUpload } from 'react-icons/fi'
import Pager from './Pager.jsx'
import { api, errorMessage } from '../api.js'
import { rupees, shortDate, shortTime } from '../format.js'

const PAGE_SIZE = 10
const OFFICIAL_PAGE = 'https://janaushadhi.gov.in/product-portfolio/product-mrp-list'

/** The official Jan Aushadhi Product & MRP List: where every generic name, price and drug code comes from. */
export default function JanAushadhiList() {
  const [q, setQ] = useState('')
  const [page, setPage] = useState(1)
  const tableTop = useRef(null)
  const [data, setData] = useState(null)
  const [error, setError] = useState('')
  const [notice, setNotice] = useState('')
  const [busy, setBusy] = useState(false)
  const fileInput = useRef(null)

  useEffect(() => {
    const t = setTimeout(() => {
      api
        .janAushadhi(q || undefined, PAGE_SIZE, page)
        .then((d) => {
          setData(d)
          setError('')
        })
        .catch((e) => setError(errorMessage(e)))
    }, 200)
    return () => clearTimeout(t)
  }, [q, page, notice])

  const goTo = (n) => {
    setPage(n)
    tableTop.current?.scrollIntoView({ behavior: 'smooth', block: 'start' })
  }

  const upload = async (file) => {
    if (!file) return
    setBusy(true)
    setError('')
    try {
      const info = await api.uploadJanAushadhi(file)
      setPage(1)
      setNotice(`Updated: ${info.total} products (${info.priced} with a published MRP).`)
    } catch (e) {
      setError(errorMessage(e))
    } finally {
      setBusy(false)
      if (fileInput.current) fileInput.current.value = ''
    }
  }

  const info = data?.info
  return (
    <div>
      <div className="grid grid-cols-2 gap-4 xl:grid-cols-4">
        <Stat label="Products on the list" value={info?.total ?? '…'} sub="Jan Aushadhi Product & MRP List" />
        <Stat label="With a published MRP" value={info?.priced ?? '…'} sub="MRP 0 = under process, skipped" />
        <div className="rounded-2xl bg-brand p-4 text-white shadow-sm">
          <div className="text-sm font-medium text-teal-100">Source</div>
          <div className="mt-1 text-lg font-extrabold leading-tight">janaushadhi.gov.in</div>
          <div className="truncate text-xs text-teal-100">{info?.source}</div>
        </div>
        <Stat
          label="Loaded"
          value={<span className="text-lg">{info?.loadedAt ? shortDate(info.loadedAt) : '…'}</span>}
          sub={info?.loadedAt ? `at ${shortTime(info.loadedAt)}` : ''}
        />
      </div>

      <section ref={tableTop} className="mt-5 scroll-mt-4 overflow-hidden rounded-2xl border border-slate-200 bg-white shadow-sm">
        <div className="flex flex-col gap-3 border-b border-slate-200 p-4 lg:flex-row lg:items-center">
          <div className="relative lg:w-[460px]">
            <FiSearch className="pointer-events-none absolute left-3.5 top-1/2 -translate-y-1/2 text-slate-400" aria-hidden />
            <label htmlFor="ja-search" className="sr-only">
              Search the Jan Aushadhi list
            </label>
            <input
              id="ja-search"
              type="search"
              value={q}
              onChange={(e) => {
                setQ(e.target.value)
                setPage(1)
              }}
              placeholder="Search generic name, drug code or group, e.g. Metformin"
              className="h-11 w-full rounded-xl border border-slate-300 pl-10 pr-3 text-sm outline-none focus:border-brand focus:ring-2 focus:ring-teal-100"
            />
          </div>
          <div className="flex flex-wrap gap-2 lg:ml-auto">
            <a
              href={OFFICIAL_PAGE}
              target="_blank"
              rel="noreferrer"
              className="flex h-11 items-center gap-2 rounded-xl border border-slate-300 bg-white px-4 text-sm font-semibold hover:bg-slate-50"
            >
              Official page <FiExternalLink aria-hidden />
            </a>
            <button
              type="button"
              onClick={() => fileInput.current?.click()}
              disabled={busy}
              className="flex h-11 items-center gap-2 rounded-xl bg-brand px-4 text-sm font-bold text-white hover:bg-brand-dark disabled:opacity-60"
            >
              <FiUpload aria-hidden /> {busy ? 'Updating…' : 'Upload newer list'}
            </button>
            <input ref={fileInput} type="file" accept=".csv,text/csv" className="hidden" onChange={(e) => upload(e.target.files?.[0])} />
          </div>
        </div>

        {notice && <p className="border-b border-emerald-100 bg-emerald-50 px-4 py-2.5 text-sm text-emerald-800">{notice}</p>}
        {error && <p className="border-b border-red-100 bg-red-50 px-4 py-2.5 text-sm text-red-700">{error}</p>}

        <div className="overflow-x-auto">
          <table className="w-full min-w-[860px] text-sm">
            <thead className="bg-slate-50 text-left text-xs font-semibold text-slate-600">
              <tr>
                <th className="px-5 py-3 font-semibold">Drug code</th>
                <th className="px-3 py-3 font-semibold">Generic name</th>
                <th className="px-3 py-3 font-semibold">Unit size</th>
                <th className="px-3 py-3 text-right font-semibold">MRP</th>
                <th className="px-3 py-3 text-right font-semibold">Per unit</th>
                <th className="px-5 py-3 font-semibold">Group</th>
              </tr>
            </thead>
            <tbody className="divide-y divide-slate-100">
              {data?.items.map((p) => (
                <tr key={p.drugCode} className="hover:bg-slate-50/60">
                  <td className="px-5 py-3 font-mono text-xs font-semibold text-emerald-700">{p.drugCode}</td>
                  <td className="px-3 py-3">{p.genericName}</td>
                  <td className="px-3 py-3 text-slate-600">{p.unitSize}</td>
                  <td className="px-3 py-3 text-right font-semibold">
                    {p.priced ? rupees(p.mrp) : <span className="text-xs font-normal text-amber-700">under process</span>}
                  </td>
                  <td className="px-3 py-3 text-right text-slate-600">{p.priced && p.unitCount > 1 ? rupees(Number(p.unitPrice).toFixed(2)) : '–'}</td>
                  <td className="px-5 py-3 text-xs text-slate-500">{p.groupName}</td>
                </tr>
              ))}
              {data && data.items.length === 0 && (
                <tr>
                  <td colSpan={6} className="px-5 py-10 text-center text-slate-500">
                    Nothing on the list matches “{q}”.
                  </td>
                </tr>
              )}
            </tbody>
          </table>
        </div>
        {data && data.matched > 0 && <Pager page={data.page} pageSize={data.pageSize} total={data.matched} onPage={goTo} noun="product" />}
      </section>
    </div>
  )
}

function Stat({ label, value, sub }) {
  return (
    <div className="rounded-2xl border border-slate-200 bg-white p-4 shadow-sm">
      <div className="text-sm font-medium text-slate-500">{label}</div>
      <div className="mt-1 text-[28px] font-extrabold leading-tight">{value}</div>
      <div className="truncate text-xs text-slate-500">{sub}</div>
    </div>
  )
}

