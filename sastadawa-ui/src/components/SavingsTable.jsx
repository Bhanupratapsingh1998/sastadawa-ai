import { pct, rupees } from '../format.js'

/** "Branded vs generic, per medicine" table with price bars. Unmatched rows say "No generic found". */
export default function SavingsTable({ result }) {
  const max = Math.max(1, ...result.items.filter((i) => i.matched).map((i) => Number(i.brandMrp)))
  return (
    <section className="overflow-hidden rounded-2xl border border-slate-200 bg-white shadow-sm">
      <div className="flex flex-wrap items-center justify-between gap-2 border-b border-slate-200 px-5 py-4">
        <h2 className="text-base font-bold">Branded vs generic, per medicine</h2>
        <div className="flex items-center gap-4 text-xs text-slate-600">
          <Legend color="bg-branded" label="Branded price" />
          <Legend color="bg-generic" label="Generic price" />
        </div>
      </div>

      {/* Desktop / tablet table */}
      <div className="hidden overflow-x-auto sm:block">
        <table className="w-full text-sm">
          <thead className="bg-slate-50 text-left text-xs font-semibold text-slate-600">
            <tr>
              <th className="px-5 py-3 font-semibold">Prescribed</th>
              <th className="px-3 py-3 font-semibold">Generic (Jan Aushadhi)</th>
              <th className="px-3 py-3 text-right font-semibold">Branded</th>
              <th className="px-3 py-3 text-right font-semibold">Generic</th>
              <th className="px-3 py-3 text-right font-semibold">You save</th>
              <th className="hidden px-5 py-3 font-semibold lg:table-cell">Price comparison</th>
            </tr>
          </thead>
          <tbody className="divide-y divide-slate-100">
            {result.items.map((i, k) => (
              <tr key={k}>
                <td className="px-5 py-4">
                  <div className="font-semibold">{i.prescribed}</div>
                  <div className="text-xs text-slate-500">{[i.salt, i.strength].filter(Boolean).join(' ')}</div>
                </td>
                {i.matched ? (
                  <>
                    <td className="px-3 py-4">
                      <div>{i.generic}</div>
                      <FormBadge item={i} />
                      {i.drugCode && <div className="text-xs text-emerald-700">Code {i.drugCode}</div>}
                    </td>
                    <td className="px-3 py-4 text-right font-semibold text-red-600">{rupees(i.brandMrp)}</td>
                    <td className="px-3 py-4 text-right font-semibold text-emerald-600">{rupees(i.genericMrp)}</td>
                    <td className="whitespace-nowrap px-3 py-4 text-right font-bold">
                      {rupees(i.saving)} <span className="text-xs font-semibold text-emerald-700">{i.savingPercent}%</span>
                    </td>
                    <td className="hidden w-[28%] px-5 py-4 lg:table-cell">
                      <Bars brand={i.brandMrp} generic={i.genericMrp} max={max} />
                    </td>
                  </>
                ) : (
                  <td colSpan={5} className="px-3 py-4 text-slate-500">
                    <span className="rounded-md bg-slate-100 px-2 py-1 text-xs font-semibold text-slate-600">No generic found</span>
                    <span className="ml-2 text-xs">Not in the catalog with the same salt, strength and form — keep the prescribed medicine.</span>
                  </td>
                )}
              </tr>
            ))}
          </tbody>
          <tfoot>
            <tr className="bg-brand-soft font-bold">
              <td className="px-5 py-4" colSpan={2}>
                Total
              </td>
              <td className="px-3 py-4 text-right text-red-600">{rupees(result.brandTotal)}</td>
              <td className="px-3 py-4 text-right text-emerald-600">{rupees(result.genericTotal)}</td>
              <td className="whitespace-nowrap px-3 py-4 text-right">
                {rupees(result.totalSaving)} <span className="text-xs text-emerald-700">{result.savingPercent}%</span>
              </td>
              <td className="hidden lg:table-cell" />
            </tr>
          </tfoot>
        </table>
      </div>

      {/* Phone layout */}
      <ul className="divide-y divide-slate-100 sm:hidden">
        {result.items.map((i, k) => (
          <li key={k} className="px-4 py-3">
            <div className="flex items-start justify-between gap-3">
              <div className="min-w-0">
                <div className="font-semibold">{i.prescribed}</div>
                <div className="text-xs text-slate-500">{i.matched ? `→ ${i.generic}` : [i.salt, i.strength].filter(Boolean).join(' ')}</div>
                {i.matched && <FormBadge item={i} />}
              </div>
              {i.matched ? (
                <div className="text-right text-sm">
                  <span className="text-red-600">{rupees(i.brandMrp)}</span>
                  <span className="mx-1 text-slate-400">→</span>
                  <span className="font-bold text-emerald-600">{rupees(i.genericMrp)}</span>
                  <div className="text-xs font-bold text-emerald-700">save {i.savingPercent}%</div>
                </div>
              ) : (
                <span className="shrink-0 rounded-md bg-slate-100 px-2 py-1 text-xs font-semibold text-slate-600">No generic found</span>
              )}
            </div>
            {i.matched && (
              <div className="mt-2">
                <Bars brand={i.brandMrp} generic={i.genericMrp} max={max} />
              </div>
            )}
          </li>
        ))}
        <li className="flex justify-between bg-brand-soft px-4 py-3 text-sm font-bold">
          <span>Total</span>
          <span>
            <span className="text-red-600">{rupees(result.brandTotal)}</span> → <span className="text-emerald-600">{rupees(result.genericTotal)}</span>
          </span>
        </li>
      </ul>
    </section>
  )
}

/** "Tablet · SR", plus a nudge when the prescription did not say Tab./Cap./Syp. so the form couldn't be cross-checked. */
function FormBadge({ item }) {
  return (
    <div className="mt-0.5 flex flex-wrap items-center gap-1.5 text-xs">
      {item.formLabel && <span className="rounded bg-teal-50 px-1.5 py-0.5 font-medium text-teal-800">{item.formLabel}</span>}
      {!item.formWritten && (
        <span className="rounded bg-amber-50 px-1.5 py-0.5 font-medium text-amber-800" title="The prescription doesn't say tablet, capsule or syrup">
          Form not written · confirm with pharmacist
        </span>
      )}
    </div>
  )
}

function Bars({ brand, generic, max }) {
  return (
    <div className="flex flex-col gap-1" aria-hidden>
      <div className="h-2 rounded-full bg-branded" style={{ width: `${Math.max(3, pct(brand, max))}%` }} />
      <div className="h-2 rounded-full bg-generic" style={{ width: `${Math.max(3, pct(generic, max))}%` }} />
    </div>
  )
}

function Legend({ color, label }) {
  return (
    <span className="flex items-center gap-1.5">
      <span className={`h-2.5 w-2.5 rounded-sm ${color}`} /> {label}
    </span>
  )
}
