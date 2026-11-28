import { FiCheck, FiX } from 'react-icons/fi'
import { LogoTile } from './AgentLogo.jsx'
import { seconds } from '../format.js'

export const STEPS = [
  { index: 1, title: 'Read prescription', waiting: 'AI reads medicines, dosage and duration' },
  { index: 2, title: 'Find generics', waiting: 'Match salt, strength, form and release type in the Jan Aushadhi catalog' },
  { index: 3, title: 'Calculate savings', waiting: 'Compare brand MRP with generic MRP' },
  { index: 4, title: 'Report and share', waiting: 'PDF, email and WhatsApp link' },
]

/** One step of the agent's timeline. status: waiting | running | done | error */
export function StepCard({ index, title, status = 'waiting', detail, durationMs, last }) {
  return (
    <li className="relative flex gap-3 pb-4 last:pb-0">
      {!last && (
        <span
          className={`absolute left-[13px] top-7 h-[calc(100%-1.5rem)] w-0.5 ${
            status === 'done' ? 'bg-emerald-500/60' : 'bg-slate-700'
          }`}
          aria-hidden
        />
      )}
      <StatusIcon status={status} />
      <div className="min-w-0 flex-1">
        <div className="flex items-baseline justify-between gap-2">
          <span
            className={`text-[15px] font-semibold ${
              status === 'waiting' ? 'text-slate-400' : status === 'running' ? 'text-teal-300' : status === 'error' ? 'text-red-300' : 'text-white'
            }`}
          >
            {index}. {title}
          </span>
          <span className={`shrink-0 text-xs ${status === 'running' ? 'font-semibold text-amber-300' : 'text-slate-400'}`}>
            {status === 'done' ? seconds(durationMs) : status === 'running' ? 'running' : status === 'error' ? 'failed' : 'waiting'}
          </span>
        </div>
        <p className={`mt-0.5 text-[13px] leading-snug ${status === 'error' ? 'text-red-300' : 'text-slate-400'}`}>{detail}</p>
      </div>
    </li>
  )
}

function StatusIcon({ status }) {
  if (status === 'done')
    return (
      <span className="z-10 flex h-7 w-7 shrink-0 items-center justify-center rounded-full bg-emerald-500 text-white">
        <FiCheck strokeWidth={3} aria-label="done" />
      </span>
    )
  if (status === 'error')
    return (
      <span className="z-10 flex h-7 w-7 shrink-0 items-center justify-center rounded-full bg-red-500 text-white">
        <FiX strokeWidth={3} aria-label="failed" />
      </span>
    )
  if (status === 'running')
    return (
      <span
        className="z-10 h-7 w-7 shrink-0 rounded-full border-[3px] border-teal-400 border-r-slate-700 animate-spin-slow"
        aria-label="running"
      />
    )
  return <span className="z-10 h-7 w-7 shrink-0 rounded-full border-2 border-dashed border-slate-600 bg-navy" aria-label="waiting" />
}

/**
 * The dark "Processing steps" panel from the workspace design.
 * steps: { [index]: { status, detail, durationMs } }
 */
export function StepsPanel({ steps, elapsedMs, finished, failed, extractedJson }) {
  const doneCount = STEPS.filter((s) => steps[s.index]?.status === 'done').length
  return (
    <section className="rounded-2xl bg-navy p-5 text-white shadow-sm" aria-live="polite">
      <div className="flex items-center gap-3">
        <LogoTile size={36} dark />
        <div className="flex-1">
          <h2 className="text-base font-bold leading-tight">Processing steps</h2>
          <p className="text-xs text-slate-400">by SastaDawa AI agent</p>
        </div>
        {finished ? (
          <span className="rounded-full border border-emerald-700 bg-emerald-950 px-2.5 py-1 text-xs font-bold text-emerald-300">
            Completed · {seconds(elapsedMs)}
          </span>
        ) : failed ? (
          <span className="rounded-full border border-red-800 bg-red-950 px-2.5 py-1 text-xs font-bold text-red-300">Stopped</span>
        ) : (
          <span className="rounded-full border border-teal-800 bg-teal-950 px-2.5 py-1 text-xs font-bold text-teal-300">
            LIVE · {seconds(elapsedMs)}
          </span>
        )}
      </div>

      {!finished && !failed && (
        <div className="mt-4 h-1.5 overflow-hidden rounded-full bg-slate-800" role="progressbar" aria-valuenow={doneCount} aria-valuemin={0} aria-valuemax={4}>
          <div className="h-full rounded-full bg-teal-400 transition-all duration-500" style={{ width: `${Math.max(6, doneCount * 25)}%` }} />
        </div>
      )}

      <ol className="mt-5">
        {STEPS.map((s, i) => {
          const st = steps[s.index]
          return (
            <StepCard
              key={s.index}
              index={s.index}
              title={s.title}
              status={st?.status ?? 'waiting'}
              detail={st?.detail ?? s.waiting}
              durationMs={st?.durationMs}
              last={i === STEPS.length - 1}
            />
          )
        })}
      </ol>

      {/* Folded once the scan is done, so the result page stays short; open while it's running */}
      <details open={!finished} className="group mt-5 rounded-xl border border-slate-700/80 bg-slate-900/60 p-3">
        <summary className="flex cursor-pointer list-none items-center justify-between text-[11px] font-bold uppercase tracking-wider text-violet-300">
          Extracted medicines (JSON)
          <span className="font-semibold normal-case tracking-normal text-slate-400 group-open:hidden">Show AI output</span>
          <span className="hidden font-semibold normal-case tracking-normal text-slate-400 group-open:inline">Hide</span>
        </summary>
        <div className="mt-2">
          {extractedJson ? (
            <pre className="max-h-44 overflow-auto font-mono text-[11.5px] leading-[17px] text-slate-300">{prettyJson(extractedJson)}</pre>
          ) : (
            <p className="font-mono text-[11.5px] text-slate-500">{failed ? '—' : 'Waiting for the AI agent…'}</p>
          )}
        </div>
      </details>
    </section>
  )
}

function prettyJson(raw) {
  try {
    return JSON.stringify(JSON.parse(raw), null, 2)
  } catch {
    return raw
  }
}
