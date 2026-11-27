import { useCallback, useEffect, useMemo, useRef, useState } from 'react'
import { FiEdit2, FiPlus, FiSearch, FiTrash2, FiUpload, FiX } from 'react-icons/fi'
import { api, errorMessage } from '../api.js'
import { rupees } from '../format.js'

const BASE_CATEGORIES = ['Antibiotic', 'Gastro', 'Pain & fever', 'Diabetes', 'Heart & BP', 'Thyroid', 'Vitamins']
const EMPTY = { brandName: '', manufacturer: '', salt: '', strength: '', form: 'Tablet', release: 'IR', pack: '', category: '', brandMrp: '', genericName: '', genericMrp: '', drugCode: '' }
const FORMS = ['Tablet', 'Capsule', 'Syrup', 'Suspension', 'Injection', 'Drops', 'Cream', 'Ointment', 'Gel', 'Inhaler', 'Sachet']
const RELEASES = [
  ['IR', 'Normal (IR)'],
  ['SR', 'Sustained / extended (SR, ER, XR, CR)'],
  ['DR', 'Delayed / enteric-coated (DR, EC)'],
  ['MR', 'Modified (MR)'],
]

export default function Catalog() {
  const [all, setAll] = useState([]) // whole catalog, for the stats and chips
  const [rows, setRows] = useState([])
  const [q, setQ] = useState('')
  const [category, setCategory] = useState('All')
  const [editing, setEditing] = useState(null)
  const [csvOpen, setCsvOpen] = useState(false)
  const [error, setError] = useState('')
  const [loading, setLoading] = useState(true)

  const loadAll = useCallback(() => api.medicines().then(setAll).catch((e) => setError(errorMessage(e))), [])
  useEffect(() => {
    loadAll()
  }, [loadAll])

  useEffect(() => {
    const t = setTimeout(() => {
      api
        .medicines(q || undefined, category === 'All' ? undefined : category)
        .then((r) => {
          setRows(r)
          setError('')
        })
        .catch((e) => setError(errorMessage(e)))
        .finally(() => setLoading(false))
    }, 200)
    return () => clearTimeout(t)
  }, [q, category, all])

  const categories = useMemo(() => {
    const extra = [...new Set(all.map((m) => m.category).filter(Boolean))].filter((c) => !BASE_CATEGORIES.includes(c))
    return ['All', ...BASE_CATEGORIES, ...extra]
  }, [all])

  const avgSaving = all.length ? Math.round(all.reduce((s, m) => s + m.savingPercent, 0) / all.length) : 0
  const usedCategories = [...new Set(all.map((m) => m.category).filter(Boolean))]

  return (
    <div>
      <div className="flex flex-wrap items-start justify-between gap-4">
        <div>
          <h1 className="text-2xl font-extrabold tracking-tight sm:text-[28px]">Medicine catalog</h1>
          <p className="mt-0.5 text-slate-600">
            Brand → Jan Aushadhi generic lookup, matched by salt, strength, form and release type after the AI agent reads the prescription
          </p>
        </div>
        <div className="flex gap-2.5">
          <button
            onClick={() => setCsvOpen(true)}
            className="flex items-center gap-2 rounded-xl border border-slate-300 bg-white px-4 py-2.5 text-sm font-semibold hover:bg-slate-50"
          >
            <FiUpload aria-hidden /> Upload CSV
          </button>
          <button
            onClick={() => setEditing(EMPTY)}
            className="flex items-center gap-2 rounded-xl bg-brand px-4 py-2.5 text-sm font-bold text-white hover:bg-brand-dark"
          >
            <FiPlus aria-hidden /> Add medicine
          </button>
        </div>
      </div>

      <div className="mt-6 grid grid-cols-2 gap-4 xl:grid-cols-4">
        <Stat label="Medicines in catalog" value={all.length} sub="source: medicines.csv" />
        <Stat label="Categories" value={usedCategories.length} sub={usedCategories.slice(0, 3).join(', ').toLowerCase() + (usedCategories.length > 3 ? '…' : '')} />
        <div className="rounded-2xl bg-brand p-4 text-white shadow-sm">
          <div className="text-sm font-medium text-teal-100">Average savings</div>
          <div className="mt-1 text-[28px] font-extrabold leading-tight">{avgSaving}%</div>
          <div className="text-xs text-teal-100">generic vs branded MRP</div>
        </div>
        <Stat label="Match rule" value={<span className="text-lg">Salt + strength + form</span>} sub="and release type · never brand name alone" />
      </div>

      <section className="mt-5 overflow-hidden rounded-2xl border border-slate-200 bg-white shadow-sm">
        <div className="flex flex-col gap-3 border-b border-slate-200 p-4 xl:flex-row xl:items-center">
          <div className="relative xl:w-[420px]">
            <FiSearch className="pointer-events-none absolute left-3.5 top-1/2 -translate-y-1/2 text-slate-400" aria-hidden />
            <label htmlFor="catalog-search" className="sr-only">
              Search brand or salt
            </label>
            <input
              id="catalog-search"
              type="search"
              value={q}
              onChange={(e) => setQ(e.target.value)}
              placeholder="Search brand or salt, e.g. Pantoprazole"
              className="h-11 w-full rounded-xl border border-slate-300 pl-10 pr-3 text-sm outline-none focus:border-brand focus:ring-2 focus:ring-teal-100"
            />
          </div>
          <div className="flex gap-2 overflow-x-auto pb-1 xl:pb-0" role="group" aria-label="Filter by category">
            {categories.map((c) => (
              <button
                key={c}
                onClick={() => setCategory(c)}
                aria-pressed={category === c}
                className={`whitespace-nowrap rounded-full border px-3.5 py-1.5 text-sm font-medium transition-colors ${
                  category === c ? 'border-brand bg-brand text-white' : 'border-slate-300 bg-white text-slate-700 hover:bg-slate-50'
                }`}
              >
                {c}
              </button>
            ))}
          </div>
        </div>

        {error && <p className="border-b border-red-100 bg-red-50 px-4 py-2.5 text-sm text-red-700">{error}</p>}

        <div className="overflow-x-auto">
          <table className="w-full min-w-[900px] text-sm">
            <thead className="bg-slate-50 text-left text-xs font-semibold text-slate-600">
              <tr>
                <th className="px-5 py-3 font-semibold">Brand</th>
                <th className="px-3 py-3 font-semibold">Salt & strength</th>
                <th className="px-3 py-3 font-semibold">Category</th>
                <th className="px-3 py-3 font-semibold">Generic (Jan Aushadhi)</th>
                <th className="px-3 py-3 text-right font-semibold">Brand MRP</th>
                <th className="px-3 py-3 text-right font-semibold">Generic MRP</th>
                <th className="px-3 py-3 font-semibold">Savings</th>
                <th className="px-5 py-3 text-right font-semibold">Edit</th>
              </tr>
            </thead>
            <tbody className="divide-y divide-slate-100">
              {rows.map((m) => (
                <tr key={m.id} className="hover:bg-slate-50/60">
                  <td className="px-5 py-3">
                    <div className="font-semibold">{m.brandName}</div>
                    <div className="text-xs text-slate-500">{[m.manufacturer, m.pack].filter(Boolean).join(' · ')}</div>
                  </td>
                  <td className="px-3 py-3">
                    <div>
                      {m.salt} {m.strength}
                    </div>
                    <div className="mt-0.5 text-xs text-slate-500">
                      {m.form}
                      {m.release && m.release !== 'IR' && (
                        <span className="ml-1.5 rounded bg-violet-50 px-1.5 py-0.5 font-semibold text-violet-700">{m.release}</span>
                      )}
                    </div>
                  </td>
                  <td className="px-3 py-3">
                    {m.category && <span className="rounded-md bg-slate-100 px-2 py-1 text-xs font-medium text-slate-700">{m.category}</span>}
                  </td>
                  <td className="px-3 py-3">
                    <div className="font-semibold">{m.genericName}</div>
                    <div className="text-xs font-medium text-emerald-700">Jan Aushadhi{m.drugCode ? ` · ${m.drugCode}` : ''}</div>
                  </td>
                  <td className="px-3 py-3 text-right font-semibold text-red-600">{rupees(m.brandMrp)}</td>
                  <td className="px-3 py-3 text-right font-semibold text-emerald-600">{rupees(m.genericMrp)}</td>
                  <td className="px-3 py-3">
                    <div className="flex items-center gap-3">
                      <div className="h-2 w-28 rounded-full bg-slate-200">
                        <div className="h-full rounded-full bg-generic" style={{ width: `${m.savingPercent}%` }} />
                      </div>
                      <span className="font-bold text-emerald-700">{m.savingPercent}%</span>
                    </div>
                  </td>
                  <td className="px-5 py-3 text-right">
                    <button
                      onClick={() => setEditing(m)}
                      aria-label={`Edit ${m.brandName}`}
                      className="inline-flex h-9 w-9 items-center justify-center rounded-lg border border-slate-300 text-slate-700 hover:bg-slate-100"
                    >
                      <FiEdit2 aria-hidden />
                    </button>
                  </td>
                </tr>
              ))}
              {!loading && rows.length === 0 && (
                <tr>
                  <td colSpan={8} className="px-5 py-10 text-center text-slate-500">
                    No medicines match “{q || category}”.
                  </td>
                </tr>
              )}
            </tbody>
          </table>
        </div>
        <div className="flex flex-wrap justify-between gap-2 border-t border-slate-200 px-5 py-3 text-xs text-slate-500">
          <span>
            Showing {rows.length} of {all.length} medicines
          </span>
          <span>Sample prices for demo · replace with the Jan Aushadhi product list</span>
        </div>
      </section>

      {editing && (
        <MedicineForm
          initial={editing}
          categories={categories.filter((c) => c !== 'All')}
          onClose={() => setEditing(null)}
          onSaved={() => {
            setEditing(null)
            loadAll()
          }}
        />
      )}
      {csvOpen && (
        <CsvDialog
          onClose={() => setCsvOpen(false)}
          onDone={() => {
            setCsvOpen(false)
            loadAll()
          }}
        />
      )}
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

function Dialog({ title, onClose, children }) {
  const ref = useRef(null)
  useEffect(() => {
    const onKey = (e) => e.key === 'Escape' && onClose()
    window.addEventListener('keydown', onKey)
    ref.current?.querySelector('input,select,button')?.focus()
    return () => window.removeEventListener('keydown', onKey)
  }, [onClose])
  return (
    <div className="fixed inset-0 z-40 flex items-end justify-center bg-slate-900/40 p-0 sm:items-center sm:p-4" onMouseDown={onClose}>
      <div
        ref={ref}
        role="dialog"
        aria-modal="true"
        aria-label={title}
        onMouseDown={(e) => e.stopPropagation()}
        className="animate-fade-up max-h-[92vh] w-full overflow-y-auto rounded-t-2xl bg-white p-5 shadow-xl sm:max-w-xl sm:rounded-2xl sm:p-6"
      >
        <div className="mb-4 flex items-center justify-between">
          <h2 className="text-lg font-bold">{title}</h2>
          <button onClick={onClose} aria-label="Close" className="rounded-lg p-1.5 text-slate-500 hover:bg-slate-100">
            <FiX />
          </button>
        </div>
        {children}
      </div>
    </div>
  )
}

function MedicineForm({ initial, categories, onClose, onSaved }) {
  const [m, setM] = useState({ ...EMPTY, ...initial })
  const [busy, setBusy] = useState(false)
  const [error, setError] = useState('')
  const isNew = !initial.id
  const set = (k) => (e) => setM((v) => ({ ...v, [k]: e.target.value }))

  const save = async (e) => {
    e.preventDefault()
    setBusy(true)
    setError('')
    const body = { ...m, brandMrp: Number(m.brandMrp), genericMrp: Number(m.genericMrp) }
    try {
      if (isNew) await api.addMedicine(body)
      else await api.updateMedicine(m.id, body)
      onSaved()
    } catch (err) {
      setError(errorMessage(err))
      setBusy(false)
    }
  }

  const remove = async () => {
    if (!confirm(`Delete ${m.brandName} from the catalog?`)) return
    setBusy(true)
    try {
      await api.deleteMedicine(m.id)
      onSaved()
    } catch (err) {
      setError(errorMessage(err))
      setBusy(false)
    }
  }

  return (
    <Dialog title={isNew ? 'Add medicine' : `Edit ${initial.brandName}`} onClose={onClose}>
      <form onSubmit={save} className="grid grid-cols-2 gap-3">
        <Field label="Brand name" value={m.brandName} onChange={set('brandName')} required placeholder="Pan 40" />
        <Field label="Manufacturer" value={m.manufacturer} onChange={set('manufacturer')} placeholder="Alkem" />
        <Field label="Salt" value={m.salt} onChange={set('salt')} required placeholder="Pantoprazole" />
        <Field label="Strength" value={m.strength} onChange={set('strength')} required placeholder="40mg" />
        <label className="text-sm">
          <span className="font-medium text-slate-700">Dosage form</span>
          <select
            value={m.form}
            onChange={set('form')}
            required
            className="mt-1 h-10 w-full rounded-lg border border-slate-300 bg-white px-3 outline-none focus:border-brand focus:ring-2 focus:ring-teal-100"
          >
            <option value="">Choose…</option>
            {FORMS.map((f) => (
              <option key={f}>{f}</option>
            ))}
          </select>
        </label>
        <label className="text-sm">
          <span className="font-medium text-slate-700">Release type</span>
          <select
            value={m.release || 'IR'}
            onChange={set('release')}
            className="mt-1 h-10 w-full rounded-lg border border-slate-300 bg-white px-3 outline-none focus:border-brand focus:ring-2 focus:ring-teal-100"
          >
            {RELEASES.map(([v, label]) => (
              <option key={v} value={v}>
                {label}
              </option>
            ))}
          </select>
        </label>
        <Field label="Pack" value={m.pack} onChange={set('pack')} placeholder="Strip of 15" />
        <label className="text-sm">
          <span className="font-medium text-slate-700">Category</span>
          <input
            list="categories"
            value={m.category}
            onChange={set('category')}
            className="mt-1 h-10 w-full rounded-lg border border-slate-300 px-3 outline-none focus:border-brand focus:ring-2 focus:ring-teal-100"
          />
          <datalist id="categories">
            {categories.map((c) => (
              <option key={c} value={c} />
            ))}
          </datalist>
        </label>
        <Field label="Brand MRP (₹)" type="number" min="0.01" step="0.01" value={m.brandMrp} onChange={set('brandMrp')} required />
        <Field label="Generic MRP (₹)" type="number" min="0" step="0.01" value={m.genericMrp} onChange={set('genericMrp')} required />
        <Field label="Generic name (Jan Aushadhi)" value={m.genericName} onChange={set('genericName')} required placeholder="Pantoprazole 40" />
        <Field label="Jan Aushadhi drug code" value={m.drugCode ?? ''} onChange={set('drugCode')} placeholder="from the official list" />

        {error && <p className="col-span-2 rounded-lg bg-red-50 px-3 py-2 text-sm text-red-700">{error}</p>}

        <div className="col-span-2 mt-2 flex items-center gap-2">
          {!isNew && (
            <button type="button" onClick={remove} disabled={busy} className="flex items-center gap-1.5 rounded-xl px-3 py-2.5 text-sm font-semibold text-red-600 hover:bg-red-50">
              <FiTrash2 aria-hidden /> Delete
            </button>
          )}
          <button type="button" onClick={onClose} className="ml-auto rounded-xl border border-slate-300 px-4 py-2.5 text-sm font-semibold hover:bg-slate-50">
            Cancel
          </button>
          <button disabled={busy} className="rounded-xl bg-brand px-4 py-2.5 text-sm font-bold text-white hover:bg-brand-dark disabled:opacity-60">
            {busy ? 'Saving…' : 'Save'}
          </button>
        </div>
      </form>
    </Dialog>
  )
}

function Field({ label, ...props }) {
  return (
    <label className="text-sm">
      <span className="font-medium text-slate-700">{label}</span>
      <input {...props} className="mt-1 h-10 w-full rounded-lg border border-slate-300 px-3 outline-none focus:border-brand focus:ring-2 focus:ring-teal-100" />
    </label>
  )
}

function CsvDialog({ onClose, onDone }) {
  const [file, setFile] = useState(null)
  const [replace, setReplace] = useState(false)
  const [busy, setBusy] = useState(false)
  const [error, setError] = useState('')
  const [done, setDone] = useState(null)

  const upload = async (e) => {
    e.preventDefault()
    setBusy(true)
    setError('')
    try {
      setDone(await api.uploadCsv(file, replace))
    } catch (err) {
      setError(errorMessage(err))
    } finally {
      setBusy(false)
    }
  }

  return (
    <Dialog title="Upload catalog CSV" onClose={done ? onDone : onClose}>
      {done ? (
        <div>
          <p className="rounded-xl bg-emerald-50 px-4 py-3 text-sm text-emerald-800">
            Imported {done.imported} medicines{done.replaced ? ' (catalog replaced)' : ''}. The catalog now has {done.total}.
          </p>
          <button onClick={onDone} className="mt-4 w-full rounded-xl bg-brand py-2.5 text-sm font-bold text-white">
            Done
          </button>
        </div>
      ) : (
        <form onSubmit={upload}>
          <p className="text-sm text-slate-600">Same columns as medicines.csv:</p>
          <pre className="mt-2 overflow-x-auto rounded-lg bg-slate-100 p-3 font-mono text-[11.5px] text-slate-700">
            brandName,manufacturer,salt,strength,form,release,pack,category,brandMrp,genericName,genericMrp,drugCode
          </pre>
          <input
            type="file"
            accept=".csv,text/csv"
            required
            onChange={(e) => setFile(e.target.files?.[0] ?? null)}
            className="mt-4 block w-full text-sm file:mr-3 file:rounded-lg file:border-0 file:bg-teal-50 file:px-3 file:py-2 file:font-semibold file:text-brand"
          />
          <label className="mt-4 flex items-center gap-2 text-sm">
            <input type="checkbox" checked={replace} onChange={(e) => setReplace(e.target.checked)} className="h-4 w-4 accent-teal-700" />
            Replace the whole catalog (otherwise rows are added)
          </label>
          {error && <p className="mt-3 rounded-lg bg-red-50 px-3 py-2 text-sm text-red-700">{error}</p>}
          <div className="mt-5 flex justify-end gap-2">
            <button type="button" onClick={onClose} className="rounded-xl border border-slate-300 px-4 py-2.5 text-sm font-semibold hover:bg-slate-50">
              Cancel
            </button>
            <button disabled={!file || busy} className="rounded-xl bg-brand px-4 py-2.5 text-sm font-bold text-white hover:bg-brand-dark disabled:opacity-60">
              {busy ? 'Uploading…' : 'Upload'}
            </button>
          </div>
        </form>
      )}
    </Dialog>
  )
}
