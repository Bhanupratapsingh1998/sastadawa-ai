/** Left "Prescription" card: the photo when we have it, plus the lines the AI read (highlighted like the design). */
export default function PrescriptionCard({ scanId, photo, doctor, date, items, reading }) {
  return (
    <section className="rounded-2xl border border-slate-200 bg-white p-5 shadow-sm">
      <div className="flex items-baseline justify-between gap-2">
        <h2 className="text-base font-bold">Prescription</h2>
        <span className="text-xs text-slate-500">Scan #{scanId}</span>
      </div>

      {photo && (
        <img
          src={photo}
          alt="Uploaded prescription"
          className="mt-3 max-h-56 w-full rounded-xl border border-slate-200 bg-slate-50 object-contain"
        />
      )}

      {items?.length ? (
        <div className="mt-3 rounded-xl border border-slate-200 bg-slate-50 p-4">
          <div className="flex justify-between gap-3 border-b border-slate-300 pb-2 text-xs font-semibold text-slate-600">
            <span className="min-w-0">{doctor || 'Doctor not readable'}</span>
            <span className="shrink-0">{date}</span>
          </div>
          <ul className="mt-3 flex flex-col items-start gap-2">
            {items.map((m, i) => (
              <li key={i} className="rounded-md border-2 border-violet-500 bg-white px-2 py-0.5 text-[13px] font-semibold text-slate-800">
                {m.prescribed}
                {(m.dosage || m.duration) && (
                  <span className="font-medium text-slate-600"> — {[m.dosage, m.duration].filter(Boolean).join(' × ')}</span>
                )}
              </li>
            ))}
          </ul>
        </div>
      ) : (
        !photo && (
          <div className="mt-3 rounded-xl border border-dashed border-slate-300 bg-slate-50 p-6 text-center text-sm text-slate-500">
            {reading ? 'The AI agent is reading the photo…' : 'No medicines read'}
          </div>
        )
      )}

      <p className="mt-3 text-xs text-slate-500">
        {items?.length
          ? `AI agent read ${items.length} medicine${items.length === 1 ? '' : 's'} from the photo`
          : reading
            ? 'Reading medicines, dosage and duration…'
            : ''}
      </p>
    </section>
  )
}
