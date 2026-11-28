import { pct, rupees } from '../format.js'

/**
 * "Branded vs generic, per medicine" table with price bars. Unmatched rows say "No generic found".
 * Prices are per tablet × tablets needed for the course (or one brand pack when the course length isn't written),
 * so packs of different sizes compare fairly.
 */
export default function SavingsTable({ result }) {
  const max = Math.max(1, ...result.items.filter((i) => i.compared).map((i) => Number(i.brandCost)))
  return (
    <section className="overflow-hidden rounded-2xl border border-slate-200 bg-white shadow-sm">
      <div className="flex flex-wrap items-center justify-between gap-2 border-b border-slate-200 px-5 py-4">
        <div>
          <h2 className="text-base font-bold">Branded vs generic, per medicine</h2>
          <p className="text-xs text-slate-500">Price per tablet × tablets needed for the course</p>
        </div>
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
                  {i.matched && <Quantity item={i} />}
                </td>
                {i.matched ? (
                  <>
                    <td className="px-3 py-4">
                      <div>{i.generic}</div>
                      <FormBadge item={i} />
                      {i.drugCode && <div className="text-xs text-emerald-700">Jan Aushadhi code {i.drugCode}</div>}
                    </td>
                    <td className="px-3 py-4 text-right">
                      {i.compared ? (
                        <>
                          <div className="font-semibold text-red-600">{rupees(i.brandCost)}</div>
                          <PerUnit price={i.brandUnitPrice} item={i} />
                        </>
                      ) : (
                        <div className="text-xs text-slate-400">Brand price not in catalog</div>
                      )}
                    </td>
                    <td className="px-3 py-4 text-right">
                      <div className="font-semibold text-emerald-600">{rupees(i.genericCost)}</div>
                      <PerUnit price={i.genericUnitPrice} item={i} />
                    </td>
                    <td className="whitespace-nowrap px-3 py-4 text-right font-bold">
                      {i.compared ? (
                        <>
                          {rupees(i.saving)} <span className="text-xs font-semibold text-emerald-700">{i.savingPercent}%</span>
                        </>
                      ) : (
                        <span className="text-slate-400">–</span>
                      )}
                    </td>
                    <td className="hidden w-[26%] px-5 py-4 lg:table-cell">
                      {i.compared && <Bars brand={i.brandCost} generic={i.genericCost} max={max} />}
                    </td>
                  </>
                ) : (
                  <td colSpan={5} className="px-3 py-4 text-slate-500">
                    <span className="rounded-md bg-slate-100 px-2 py-1 text-xs font-semibold text-slate-600">No generic found</span>
                    <span className="ml-2 text-xs">Not on the Jan Aushadhi list with the same salt, strength and form — keep the prescribed medicine.</span>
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
                {i.matched && <Quantity item={i} />}
                {i.matched && <FormBadge item={i} />}
              </div>
              {i.matched ? (
                <div className="text-right text-sm">
                  {i.compared ? (
                    <>
                      <span className="text-red-600">{rupees(i.brandCost)}</span>
                      <span className="mx-1 text-slate-400">→</span>
                      <span className="font-bold text-emerald-600">{rupees(i.genericCost)}</span>
                      <div className="text-xs font-bold text-emerald-700">save {i.savingPercent}%</div>
                    </>
                  ) : (
                    <>
                      <span className="font-bold text-emerald-600">{rupees(i.genericCost)}</span>
                      <div className="text-xs text-slate-400">brand price not in catalog</div>
                    </>
                  )}
                </div>
              ) : (
                <span className="shrink-0 rounded-md bg-slate-100 px-2 py-1 text-xs font-semibold text-slate-600">No generic found</span>
              )}
            </div>
            {i.compared && (
              <div className="mt-2">
                <Bars brand={i.brandCost} generic={i.genericCost} max={max} />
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

/** "15 tablets for the course" or "1 pack of 15 · course length not written". */
export function quantityText(i) {
  // reports saved before per-tablet pricing have no tablet count: say nothing rather than "1 pack of 0"
  if (!i.quantity) return ''
  const unit = i.unitWord ?? 'tablet'
  const n = i.quantity
  const units = unit === 'ml' || n === 1 ? unit : `${unit}s`
  if (i.basis === 'course') return `${n} ${units} for the course`
  return `1 pack of ${n} · course length not written`
}

function Quantity({ item }) {
  if (!quantityText(item)) return null
  return (
    <div className={`mt-1 text-xs font-medium ${item.basis === 'course' ? 'text-slate-600' : 'text-amber-700'}`}>
      {quantityText(item)}
    </div>
  )
}

function PerUnit({ price, item }) {
  if (price == null) return null
  return (
    <div className="text-[11px] text-slate-500">
      {rupees(price)}/{item.unitWord ?? 'tablet'}
    </div>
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
