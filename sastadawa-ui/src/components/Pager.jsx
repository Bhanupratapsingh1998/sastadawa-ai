import { FiChevronLeft, FiChevronRight } from 'react-icons/fi'

/** "Showing 11–20 of 45 medicines" with Prev / page numbers / Next. Pages start at 1. */
export default function Pager({ page, pageSize, total, onPage, noun = 'item' }) {
  const pages = Math.max(1, Math.ceil(total / pageSize))
  const from = total === 0 ? 0 : (page - 1) * pageSize + 1
  const to = Math.min(page * pageSize, total)
  const n = (v) => Number(v).toLocaleString('en-IN')
  // First, last, and the pages around the current one; gaps become "…"
  const shown = [...new Set([1, page - 1, page, page + 1, pages])].filter((p) => p >= 1 && p <= pages).sort((x, y) => x - y)
  const btn = 'flex h-9 min-w-9 items-center justify-center rounded-lg px-2 text-sm font-semibold'
  const edge = `${btn} gap-1 border border-slate-300 bg-white text-slate-700 hover:bg-slate-50 disabled:cursor-not-allowed disabled:opacity-40`
  return (
    <nav aria-label="Pages" className="flex flex-col items-center justify-between gap-3 border-t border-slate-200 px-5 py-3 sm:flex-row">
      <p className="text-sm text-slate-600">
        Showing <b>{n(from)}–{n(to)}</b> of <b>{n(total)}</b> {total === 1 ? noun : `${noun}s`}
      </p>
      {pages > 1 && (
        <div className="flex items-center gap-1">
          <button type="button" disabled={page === 1} onClick={() => onPage(page - 1)} className={edge}>
            <FiChevronLeft aria-hidden /> Prev
          </button>
          {shown.map((p, k) => (
            <span key={p} className="flex items-center gap-1">
              {k > 0 && p - shown[k - 1] > 1 && <span className="px-1 text-slate-400">…</span>}
              <button
                type="button"
                onClick={() => onPage(p)}
                aria-current={p === page ? 'page' : undefined}
                className={`${btn} ${p === page ? 'bg-brand text-white' : 'text-slate-700 hover:bg-slate-100'}`}
              >
                {p}
              </button>
            </span>
          ))}
          <button type="button" disabled={page === pages} onClick={() => onPage(page + 1)} className={edge}>
            Next <FiChevronRight aria-hidden />
          </button>
        </div>
      )}
    </nav>
  )
}
