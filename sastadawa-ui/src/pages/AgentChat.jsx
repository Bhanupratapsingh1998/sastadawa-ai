import { useEffect, useRef, useState } from 'react'
import { Link } from 'react-router-dom'
import { FiArrowRight, FiCamera, FiCheck, FiExternalLink, FiMapPin, FiPaperclip, FiRotateCcw, FiX } from 'react-icons/fi'
import { EmailButton, EmailForm, EmailStatus, PdfButton, WhatsAppButton } from '../components/ShareButtons.jsx'
import { LogoTile } from '../components/AgentLogo.jsx'
import { STEPS } from '../components/StepCard.jsx'
import { quantityText } from '../components/SavingsTable.jsx'
import { api, chatStore, currentScan, errorMessage, scanPhotos } from '../api.js'
import { DISCLAIMER, rupees } from '../format.js'

const MAX_BYTES = 5 * 1024 * 1024
const GREETING = {
  id: 'hello',
  role: 'agent',
  kind: 'text',
  text: 'Hi! Send a **prescription photo**, or just **type your medicines**. I’ll fill in the comparison on the right as I work.',
}
const HOW_IT_WORKS =
  'I read the medicine names (from your photo or your message), then look each one up in the **official Jan Aushadhi Product & MRP List**. A generic is suggested only when the **salt, strength, dosage form and release type** all match — otherwise I say “No generic found” instead of guessing. Prices are compared **per tablet** for the full course.'

let nextId = Date.now()
const newId = () => `m${nextId++}`

/**
 * New scan, design C: a conversation with the agent on the left, and a live workspace on the right that fills in
 * as the agent works. The user types medicines (the agent confirms what it understood first) or sends a
 * prescription photo / PDF. The chat is kept for this tab until "New scan".
 */
export default function AgentChat() {
  const [messages, setMessages] = useState(() => {
    const saved = chatStore.load()
    return saved.length ? saved : [GREETING]
  })
  const [text, setText] = useState('')
  const [busy, setBusy] = useState(false)
  const bottom = useRef(null)
  const input = useRef(null)
  const cameraInput = useRef(null)
  const fileInput = useRef(null)

  useEffect(() => {
    chatStore.save(messages)
    bottom.current?.scrollIntoView({ behavior: 'smooth', block: 'end' })
  }, [messages])

  const add = (...msgs) => setMessages((m) => [...m, ...msgs])
  const update = (id, patch) => setMessages((m) => m.map((x) => (x.id === id ? { ...x, ...patch } : x)))
  const remove = (id) => setMessages((m) => m.filter((x) => x.id !== id))

  // The workspace follows the latest scan; its live steps / result are shared with the chat bubble
  const active = [...messages].reverse().find((m) => m.kind === 'scan') ?? null
  const pending = [...messages].reverse().find((m) => m.kind === 'confirm' && m.status === 'open') ?? null
  const live = useScanLive(active, (patch, doneText) => {
    update(active.id, patch)
    if (doneText) add({ id: newId(), role: 'agent', kind: 'text', text: doneText })
  })

  // ---- typed medicines ----
  const sendText = async (e) => {
    e?.preventDefault()
    const t = text.trim()
    if (!t || busy) return
    setText('')
    const thinking = { id: newId(), role: 'agent', kind: 'thinking', text: 'Reading your message…' }
    add({ id: newId(), role: 'user', kind: 'text', text: t }, thinking)
    setBusy(true)
    try {
      const medicines = await api.understand(t)
      remove(thinking.id)
      if (!medicines.length) {
        add({
          id: newId(),
          role: 'agent',
          kind: 'text',
          text: 'I couldn’t find medicine names in that. Try something like **“Pan 40 1-0-0 for 15 days, Dolo 650 when fever”**, or send a photo of the prescription.',
        })
      } else {
        add({ id: newId(), role: 'agent', kind: 'confirm', status: 'open', original: t, medicines })
      }
    } catch (err) {
      remove(thinking.id)
      add({ id: newId(), role: 'agent', kind: 'error', text: errorMessage(err) })
    } finally {
      setBusy(false)
    }
  }

  const confirm = async (msg) => {
    if (busy) return
    setBusy(true)
    update(msg.id, { status: 'confirmed' })
    try {
      const scanId = await api.startTyped(msg.medicines)
      currentScan.set(scanId)
      add({ id: newId(), role: 'agent', kind: 'scan', scanId, status: 'running', medicines: msg.medicines })
    } catch (err) {
      update(msg.id, { status: 'open' })
      add({ id: newId(), role: 'agent', kind: 'error', text: errorMessage(err) })
    } finally {
      setBusy(false)
    }
  }

  const editConfirm = (msg) => {
    update(msg.id, { status: 'cancelled' })
    setText(msg.original)
    input.current?.focus()
  }

  const dropMedicine = (msg, index) => {
    const medicines = msg.medicines.filter((_, i) => i !== index)
    update(msg.id, medicines.length ? { medicines } : { status: 'cancelled', medicines })
  }

  // ---- photo / PDF ----
  const sendFile = async (file) => {
    if (!file || busy) return
    if (!file.type.startsWith('image/') && file.type !== 'application/pdf')
      return add({ id: newId(), role: 'agent', kind: 'error', text: 'Please send a photo (JPG, PNG, WEBP) or a PDF of the prescription.' })
    if (file.size > MAX_BYTES) return add({ id: newId(), role: 'agent', kind: 'error', text: 'That file is larger than 5 MB. Please send a smaller photo.' })
    const local = URL.createObjectURL(file)
    const userMsg = { id: newId(), role: 'user', kind: 'photo', name: file.name, type: file.type }
    add(userMsg)
    setBusy(true)
    try {
      const scanId = await api.startScan(file)
      scanPhotos.set(scanId, { url: local, type: file.type })
      currentScan.set(scanId)
      update(userMsg.id, { scanId })
      add({ id: newId(), role: 'agent', kind: 'scan', scanId, status: 'running', photo: true })
    } catch (err) {
      add({ id: newId(), role: 'agent', kind: 'error', text: errorMessage(err) })
    } finally {
      setBusy(false)
      if (cameraInput.current) cameraInput.current.value = ''
      if (fileInput.current) fileInput.current.value = ''
    }
  }

  /** Clears the conversation and the workspace for the next prescription (finished scans stay in Reports). */
  const startOver = () => {
    if (busy) return
    chatStore.clear()
    currentScan.clear()
    setText('')
    setMessages([GREETING])
  }

  const askHow = () => add({ id: newId(), role: 'user', kind: 'text', text: 'How do you match generics?' }, { id: newId(), role: 'agent', kind: 'text', text: HOW_IT_WORKS })
  const exampleText = () => {
    setText('Pan 40 1-0-0 for 15 days, Dolo 650 when fever')
    input.current?.focus()
  }

  const agentStatus = live.result ? 'finished' : active && active.status === 'running' && !live.error ? 'working on your medicines' : pending ? 'waiting for you to confirm' : 'ready'

  return (
    <div className="grid grid-cols-1 gap-5 lg:h-[calc(100dvh-8rem)] lg:grid-cols-[440px_minmax(0,1fr)]">
      {/* ---------- Chat (left) ---------- */}
      <section className="flex h-[70dvh] min-h-0 flex-col overflow-hidden rounded-2xl bg-navy text-slate-200 lg:h-auto" aria-label="Chat with the agent">
        <div className="flex items-center gap-3 border-b border-slate-800 px-4 py-3.5">
          <LogoTile size={36} dark />
          <div>
            <div className="font-bold text-white">SastaDawa AI agent</div>
            <div className="flex items-center gap-1.5 text-xs text-slate-400">
              <span className={`h-1.5 w-1.5 rounded-full ${agentStatus === 'working on your medicines' ? 'animate-pulse bg-amber-400' : 'bg-emerald-400'}`} /> {agentStatus}
            </div>
          </div>
          {messages.length > 1 && (
            <button
              type="button"
              onClick={startOver}
              className="ml-auto flex h-9 items-center gap-1.5 rounded-lg border border-slate-700 px-3 text-xs font-semibold text-slate-300 hover:bg-slate-800"
            >
              <FiRotateCcw aria-hidden /> New chat
            </button>
          )}
        </div>

        <div className="min-h-0 flex-1 overflow-y-auto px-4 py-4" aria-live="polite">
          <div className="flex flex-col gap-3">
            {messages.map((m) => (
              <Message
                key={m.id}
                m={m}
                busy={busy}
                live={active && m.id === active.id ? live : null}
                onConfirm={() => confirm(m)}
                onEdit={() => editConfirm(m)}
                onDrop={(i) => dropMedicine(m, i)}
              />
            ))}
          </div>
          <div ref={bottom} />
        </div>

        <div className="flex flex-col gap-2 border-t border-slate-800 p-3">
          <div className="flex flex-wrap gap-2">
            <Chip onClick={() => fileInput.current?.click()}>Upload a prescription</Chip>
            <Chip onClick={exampleText}>Type medicine names</Chip>
            <Chip onClick={askHow}>How do you match?</Chip>
          </div>
          <form onSubmit={sendText} className="flex items-center gap-2">
            <button type="button" aria-label="Take a photo of the prescription" onClick={() => cameraInput.current?.click()} className="flex h-11 w-11 shrink-0 items-center justify-center rounded-xl border border-slate-700 bg-slate-900 text-slate-300 hover:bg-slate-800">
              <FiCamera className="text-lg" aria-hidden />
            </button>
            <button type="button" aria-label="Attach a photo or PDF" onClick={() => fileInput.current?.click()} className="flex h-11 w-11 shrink-0 items-center justify-center rounded-xl border border-slate-700 bg-slate-900 text-slate-300 hover:bg-slate-800">
              <FiPaperclip className="text-lg" aria-hidden />
            </button>
            <label htmlFor="agent-msg" className="sr-only">
              Message
            </label>
            <input
              ref={input}
              id="agent-msg"
              value={text}
              onChange={(e) => setText(e.target.value)}
              maxLength={1000}
              autoComplete="off"
              placeholder="Type medicines or ask…"
              className="h-11 min-w-0 flex-1 rounded-xl border border-slate-700 bg-slate-900 px-3 text-[15px] text-white outline-none placeholder:text-slate-500 focus:border-teal-400"
            />
            <button type="submit" aria-label="Send" disabled={!text.trim() || busy} className="flex h-11 w-11 shrink-0 items-center justify-center rounded-xl bg-teal-400 text-teal-950 hover:bg-teal-300 disabled:bg-slate-700 disabled:text-slate-500">
              <FiArrowRight className="text-lg" aria-hidden />
            </button>
          </form>
          <input ref={cameraInput} type="file" accept="image/*" capture="environment" className="hidden" onChange={(e) => sendFile(e.target.files?.[0])} />
          <input ref={fileInput} type="file" accept="image/*,application/pdf" className="hidden" onChange={(e) => sendFile(e.target.files?.[0])} />
        </div>
      </section>

      {/* ---------- Live workspace (right) ---------- */}
      <Workspace active={active} live={live} pending={pending} onStartOver={startOver} />
    </div>
  )
}

// ---------------- the latest scan, live ----------------

/** Streams the active scan's steps, then fetches its result. Calls onChange once with the final status. */
function useScanLive(m, onChange) {
  const [state, setState] = useState({ scanId: null, steps: {}, result: null, error: '' })
  const report = useRef(onChange)
  useEffect(() => {
    report.current = onChange
  })
  const scanId = m?.scanId ?? null
  const initialStatus = m?.status

  useEffect(() => {
    if (!scanId) return undefined
    let closed = false
    // updates for another (older) scan start from a clean state
    const patch = (fn) => setState((st) => fn(st.scanId === scanId ? st : { scanId, steps: {}, result: null, error: '' }))
    const finish = (announce) =>
      api
        .result(scanId)
        .then((r) => {
          if (closed) return
          if (r.status === 'done') {
            patch((s) => ({ ...s, result: r.result }))
            if (announce) {
              const res = r.result
              const msg =
                res.totalSaving > 0
                  ? `Done! You save **${rupees(res.totalSaving)} (${res.savingPercent}%)** on the full course. The details are on the right — tap **Check another prescription** when you’re ready for the next one.`
                  : res.matchedCount > 0
                    ? 'Done. I found the Jan Aushadhi generics — see the right. Their brand prices aren’t in our catalog yet, so there’s no saving to show.'
                    : 'Done. None of these medicines is on the Jan Aushadhi list with the same salt, strength and form, so keep them as prescribed.'
              report.current({ status: 'done' }, msg)
            }
          } else if (r.status === 'error') {
            patch((s) => ({ ...s, error: r.message }))
            report.current({ status: 'error', error: r.message })
          }
        })
        .catch(() => !closed && patch((s) => ({ ...s, error: 'This scan is no longer available.' })))

    if (initialStatus === 'done') {
      finish(false)
      return () => {
        closed = true
      }
    }
    if (initialStatus === 'error') return undefined

    const es = new EventSource(api.streamUrl(scanId))
    es.onmessage = (e) => {
      const s = JSON.parse(e.data)
      patch((st) => ({ ...st, steps: { ...st.steps, [s.index]: s } }))
    }
    es.addEventListener('done', () => {
      es.close()
      finish(true)
    })
    es.addEventListener('error', (e) => {
      if (!e.data) return
      es.close()
      const msg = JSON.parse(e.data).message
      patch((st) => ({ ...st, error: msg }))
      report.current({ status: 'error', error: msg })
    })
    es.onerror = () => {
      if (es.readyState === EventSource.CLOSED) finish(true)
    }
    return () => {
      closed = true
      es.close()
    }
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [scanId])

  if (state.scanId === scanId) return state
  return { scanId, steps: {}, result: null, error: initialStatus === 'error' ? (m?.error ?? 'This scan stopped.') : '' }
}

// ---------------- chat messages ----------------

function Message({ m, busy, live, onConfirm, onEdit, onDrop }) {
  if (m.role === 'user') {
    return (
      <div className="ml-auto max-w-[85%] animate-fade-up rounded-2xl rounded-tr-sm bg-brand px-3.5 py-2.5 text-sm leading-relaxed text-white">
        {m.kind === 'photo' ? <PhotoBubble m={m} /> : m.text}
      </div>
    )
  }
  return (
    <div className="max-w-[92%] animate-fade-up">
      {m.kind === 'text' && <DarkBubble>{rich(m.text)}</DarkBubble>}
      {m.kind === 'thinking' && (
        <DarkBubble>
          <span className="flex items-center gap-2 text-teal-300">
            <span className="h-4 w-4 animate-spin-slow rounded-full border-2 border-teal-400 border-r-slate-700" /> {m.text}
          </span>
        </DarkBubble>
      )}
      {m.kind === 'error' && <div className="rounded-2xl rounded-tl-sm border border-red-900 bg-red-950/60 px-3.5 py-2.5 text-sm text-red-200">{m.text}</div>}
      {m.kind === 'confirm' && <ConfirmCard m={m} busy={busy} onConfirm={onConfirm} onEdit={onEdit} onDrop={onDrop} />}
      {m.kind === 'scan' && <ScanSteps m={m} live={live} />}
    </div>
  )
}

function DarkBubble({ children }) {
  return <div className="rounded-2xl rounded-tl-sm border border-slate-800 bg-slate-900 px-3.5 py-2.5 text-sm leading-relaxed">{children}</div>
}

/** **bold** in agent text */
function rich(text) {
  return text.split(/(\*\*[^*]+\*\*)/g).map((part, i) => (part.startsWith('**') ? <b key={i} className="text-white">{part.slice(2, -2)}</b> : part))
}

function PhotoBubble({ m }) {
  const local = m.scanId ? scanPhotos.get(m.scanId) : null
  const isPdf = m.type === 'application/pdf'
  const src = local?.url ?? (m.scanId ? api.fileUrl(m.scanId) : null)
  return (
    <div className="flex flex-col gap-2">
      {src && !isPdf ? (
        <img src={src} alt="Prescription you sent" className="max-h-44 w-48 rounded-lg bg-white object-contain" />
      ) : (
        <div className="flex h-14 w-48 items-center justify-center rounded-lg bg-teal-800 text-xs">{isPdf ? 'PDF prescription' : 'Uploading…'}</div>
      )}
      <span className="text-xs text-teal-50">Here’s my prescription.</span>
    </div>
  )
}

function ConfirmCard({ m, busy, onConfirm, onEdit, onDrop }) {
  const open = m.status === 'open'
  return (
    <div className={`rounded-2xl rounded-tl-sm border bg-slate-900 px-3.5 py-3 text-sm ${open ? 'border-teal-500' : 'border-slate-800'}`}>
      <p>
        I understood <b className="text-white">{m.medicines.length} medicine{m.medicines.length === 1 ? '' : 's'}</b>.{open ? ' Is this right?' : ''}
      </p>
      <ul className="mt-2 divide-y divide-slate-800 rounded-xl border border-slate-800">
        {m.medicines.map((x, i) => (
          <li key={i} className="flex items-center gap-2 px-3 py-2">
            <div className="min-w-0 flex-1">
              <div className="font-semibold text-white">{x.name || x.salt}</div>
              <div className="text-xs text-slate-400">
                {[x.salt ? `${x.salt} ${x.strength}`.trim() : 'salt not known — I’ll match by brand name', x.form, x.release].filter(Boolean).join(' · ')}
                {(x.dosage || x.duration) && <span className="text-teal-300"> · {[x.dosage, x.duration].filter(Boolean).join(' × ')}</span>}
              </div>
            </div>
            {open && (
              <button type="button" onClick={() => onDrop(i)} aria-label={`Remove ${x.name}`} className="rounded-md p-1.5 text-slate-500 hover:bg-slate-800 hover:text-slate-200">
                <FiX aria-hidden />
              </button>
            )}
          </li>
        ))}
      </ul>
      {open ? (
        <div className="mt-2.5 flex flex-wrap gap-2">
          <button type="button" onClick={onConfirm} disabled={busy} className="flex h-9 items-center gap-1.5 rounded-xl bg-teal-400 px-3.5 text-sm font-semibold text-teal-950 hover:bg-teal-300 disabled:opacity-60">
            <FiCheck aria-hidden /> Yes, find generics
          </button>
          <button type="button" onClick={onEdit} className="h-9 rounded-xl bg-slate-800 px-3.5 text-sm font-semibold text-slate-200 hover:bg-slate-700">
            Edit
          </button>
        </div>
      ) : (
        <p className="mt-2 text-xs text-slate-500">{m.status === 'confirmed' ? 'Confirmed.' : 'Edited — see your next message.'}</p>
      )}
    </div>
  )
}

/** The agent's steps in the chat (live for the latest scan). */
function ScanSteps({ m, live }) {
  if (!live) {
    return (
      <DarkBubble>
        <span className="flex items-center gap-2 text-slate-400">
          <FiCheck className="text-emerald-400" aria-hidden /> Scan #{m.scanId} {m.status === 'error' ? 'stopped' : 'finished'} ·{' '}
          <Link to={`/result/${m.scanId}`} className="text-teal-300 underline">
            report
          </Link>
        </span>
      </DarkBubble>
    )
  }
  if (live.error) return <div className="rounded-2xl rounded-tl-sm border border-red-900 bg-red-950/60 px-3.5 py-2.5 text-sm text-red-200">{live.error}</div>
  const finished = !!live.result
  return (
    <div className="flex flex-col gap-1.5 rounded-2xl rounded-tl-sm border border-slate-800 bg-slate-900 px-3.5 py-3 text-sm">
      {STEPS.map((s) => {
        const st = live.steps[s.index]
        const status = finished ? 'done' : (st?.status ?? 'waiting')
        return (
          <div key={s.index} className={`flex items-start gap-2 ${status === 'running' ? 'text-teal-300' : status === 'waiting' ? 'text-slate-500' : ''}`}>
            <StepDot status={status} />
            <span className="leading-snug">
              {s.title}
              {st?.detail && status !== 'waiting' ? <span className="block text-xs text-slate-400">{st.detail}</span> : null}
            </span>
          </div>
        )
      })}
    </div>
  )
}

function StepDot({ status }) {
  if (status === 'done')
    return (
      <span className="mt-0.5 flex h-[18px] w-[18px] shrink-0 items-center justify-center rounded-full bg-emerald-500 text-white">
        <FiCheck className="text-[11px]" strokeWidth={4} aria-hidden />
      </span>
    )
  if (status === 'running') return <span className="mt-0.5 h-[18px] w-[18px] shrink-0 animate-spin-slow rounded-full border-[2.5px] border-teal-400 border-r-slate-700" />
  return <span className="mt-0.5 h-[18px] w-[18px] shrink-0 rounded-full border-2 border-dashed border-slate-600" />
}

function Chip({ onClick, children }) {
  return (
    <button type="button" onClick={onClick} className="h-8 shrink-0 whitespace-nowrap rounded-full border border-slate-700 bg-slate-900 px-3 text-xs font-medium text-slate-300 hover:bg-slate-800">
      {children}
    </button>
  )
}

// ---------------- live workspace ----------------

function Workspace({ active, live, pending, onStartOver }) {
  const result = live.result
  // Medicines known before the result: the confirmed list (typed) or what the AI read (photo, step 1's data)
  let known = active?.medicines ?? null
  if (!known && live.steps[1]?.data) {
    try {
      known = JSON.parse(live.steps[1].data).medicines ?? null
    } catch {
      known = null
    }
  }

  // Reveal rows one by one when the result arrives, so the workspace visibly fills in
  const [reveal, setReveal] = useState({ id: null, shown: 0 })
  const [emailOpen, setEmailOpen] = useState(false)
  const [emailed, setEmailed] = useState(null)
  const resultId = result?.scanId
  const shown = reveal.id === resultId ? reveal.shown : 0
  useEffect(() => {
    if (!resultId) return undefined
    const total = result.items.length
    let n = 0
    const t = setInterval(() => {
      n += 1
      setReveal({ id: resultId, shown: n })
      if (n >= total) clearInterval(t)
    }, 350)
    return () => clearInterval(t)
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [resultId])

  if (!active) return <EmptyWorkspace pending={pending} />

  const allShown = result && shown >= result.items.length
  const shownItems = result ? result.items.slice(0, shown) : []
  const compared = shownItems.filter((i) => i.compared)
  const brandSoFar = compared.reduce((s, i) => s + Number(i.brandCost), 0)
  const genericSoFar = compared.reduce((s, i) => s + Number(i.genericCost), 0)
  const rows = result ? result.items : (known ?? []).map((k) => ({ prescribed: k.name, salt: k.salt, strength: k.strength, pending: true }))
  const doneCount = result ? shown : 0

  return (
    <section className="flex min-h-0 flex-col gap-4 overflow-y-auto" aria-live="polite">
      <div className="flex flex-wrap items-center gap-3">
        <h1 className="text-2xl font-extrabold tracking-tight">Your savings</h1>
        {allShown ? (
          <span className="rounded-full bg-emerald-50 px-2.5 py-1 text-xs font-semibold text-emerald-700">✓ Complete · #{result.scanId}</span>
        ) : live.error ? (
          <span className="rounded-full bg-red-50 px-2.5 py-1 text-xs font-semibold text-red-700">Stopped</span>
        ) : (
          <span className="flex items-center gap-1.5 rounded-full bg-teal-50 px-2.5 py-1 text-xs font-semibold text-teal-800">
            <span className="h-1.5 w-1.5 animate-pulse rounded-full bg-teal-600" /> updating live
          </span>
        )}
        {active.photo && (
          <a href={api.fileUrl(active.scanId)} target="_blank" rel="noreferrer" className="ml-auto inline-flex items-center gap-1 text-sm font-medium text-brand hover:underline">
            Prescription photo <FiExternalLink aria-hidden />
          </a>
        )}
      </div>

      {live.error ? (
        <div className="rounded-2xl border border-red-200 bg-red-50 p-5 text-sm text-red-800">{live.error}</div>
      ) : (
        <>
          <div className="grid grid-cols-1 gap-3 sm:grid-cols-3">
            <Total label="Branded" value={result ? rupees(allShown ? result.brandTotal : brandSoFar) : '…'} sub={allShown ? 'for the full course' : 'so far'} cls="text-red-600" />
            <Total label="Jan Aushadhi" value={result ? rupees(allShown ? result.genericTotal : genericSoFar) : '…'} sub={allShown ? 'same course' : 'so far'} cls="text-emerald-600" />
            <div className="rounded-2xl bg-brand p-4 text-white shadow-sm">
              <div className="text-sm text-teal-100">You save</div>
              <div className="mt-1 text-[26px] font-extrabold leading-tight">
                {result ? rupees(allShown ? result.totalSaving : brandSoFar - genericSoFar) : '…'}
                {allShown && result.savingPercent > 0 && <span className="ml-2 rounded-md bg-white px-1.5 text-sm font-bold text-brand">{result.savingPercent}%</span>}
              </div>
              <div className="text-xs text-teal-100">{result ? `${doneCount} of ${result.items.length} done` : 'working…'}</div>
            </div>
          </div>

          <ul className="flex flex-col gap-3">
            {rows.length === 0 && (
              <li className="flex items-center gap-3 rounded-2xl border border-slate-200 bg-white px-4 py-4 text-sm text-slate-500">
                <span className="h-[18px] w-[18px] animate-spin-slow rounded-full border-[2.5px] border-teal-500 border-r-slate-200" /> Reading the medicines…
              </li>
            )}
            {rows.map((i, k) => (
              <MedicineCard key={k} i={i} ready={result && k < shown} />
            ))}
          </ul>

          <div className="flex flex-wrap items-center gap-2">
            <WorkspaceLink enabled={allShown} to={`/result/${active.scanId}`} primary>
              Open full report
            </WorkspaceLink>
            <PdfButton id={active.scanId} enabled={allShown} />
            <EmailButton enabled={allShown} open={emailOpen} onClick={() => setEmailOpen((o) => !o)} />
            <WhatsAppButton result={result} enabled={allShown} />
            <WorkspaceLink enabled={allShown && result.matchedCount > 0} to={`/result/${active.scanId}?tab=buy`}>
              <FiMapPin aria-hidden /> Find Kendra
            </WorkspaceLink>
            {!allShown && <span className="text-xs text-slate-500">available when the agent finishes</span>}
            {allShown && (
              <button
                type="button"
                onClick={onStartOver}
                className="ml-auto inline-flex h-10 items-center gap-1.5 rounded-xl bg-ink px-4 text-sm font-semibold text-white hover:bg-slate-800"
              >
                <FiRotateCcw aria-hidden /> Check another prescription
              </button>
            )}
          </div>
          {allShown && emailOpen && (
            <EmailForm
              id={active.scanId}
              initial={emailed?.email}
              onSent={(r) => {
                setEmailed(r)
                setEmailOpen(false)
              }}
              onClose={() => setEmailOpen(false)}
            />
          )}
          {allShown && emailed?.scanId === active.scanId && <EmailStatus r={emailed} />}
          <p className="rounded-xl border border-amber-200 bg-amber-50 px-4 py-2.5 text-xs text-amber-800">{DISCLAIMER}</p>
        </>
      )}
    </section>
  )
}

/** One medicine: what the doctor wrote (branded) next to the Jan Aushadhi generic, with the saving under it. */
function MedicineCard({ i, ready }) {
  const per = (v) => (v != null && i.unitWord ? `${rupees(v)} / ${i.unitWord}` : '')
  return (
    <li className={`rounded-2xl border border-slate-200 bg-white p-3 shadow-sm ${ready ? 'animate-fade-up' : ''}`}>
      <div className="grid grid-cols-1 items-stretch gap-2 sm:grid-cols-[minmax(0,1fr)_auto_minmax(0,1fr)]">
        {/* Branded */}
        <div className="rounded-xl bg-red-50/70 p-3">
          <div className="text-[11px] font-bold uppercase tracking-wide text-red-700">Branded · prescribed</div>
          <div className="mt-0.5 font-semibold text-slate-900">{i.prescribed}</div>
          {i.salt && <div className="text-xs text-slate-500">{[i.salt, i.strength].filter(Boolean).join(' ')}</div>}
          {ready && i.compared && (
            <div className="mt-1.5">
              <span className="text-lg font-extrabold text-red-600">{rupees(i.brandCost)}</span>
              <span className="ml-1.5 text-xs text-slate-500">{per(i.brandUnitPrice)}</span>
            </div>
          )}
          {ready && i.matched && !i.compared && <div className="mt-1.5 text-xs text-slate-500">Brand price not in catalog</div>}
        </div>

        <div className="flex items-center justify-center text-slate-400" aria-hidden>
          {ready ? (
            <FiArrowRight className="rotate-90 text-xl sm:rotate-0" />
          ) : (
            <span className="h-[18px] w-[18px] animate-spin-slow rounded-full border-[2.5px] border-teal-500 border-r-slate-200" />
          )}
        </div>

        {/* Jan Aushadhi generic */}
        {!ready ? (
          <div className="flex flex-col justify-center gap-2 rounded-xl bg-slate-50 p-3">
            <div className="text-xs text-slate-500">Finding the same-salt generic on the official list…</div>
            <span className="h-2.5 w-28 rounded-full bg-slate-200" aria-hidden />
          </div>
        ) : i.matched ? (
          <div className="rounded-xl bg-emerald-50 p-3">
            <div className="flex items-center gap-1 text-[11px] font-bold uppercase tracking-wide text-emerald-700">
              <FiCheck strokeWidth={3} aria-hidden /> Jan Aushadhi generic
            </div>
            <div className="mt-0.5 font-semibold text-slate-900">{i.generic}</div>
            <div className="text-xs text-slate-500">Code {i.drugCode} · same salt, strength &amp; form</div>
            <div className="mt-1.5">
              <span className="text-lg font-extrabold text-emerald-700">{rupees(i.genericCost)}</span>
              <span className="ml-1.5 text-xs text-slate-500">{per(i.genericUnitPrice)}</span>
            </div>
          </div>
        ) : (
          <div className="flex flex-col justify-center rounded-xl bg-slate-100 p-3">
            <div className="flex items-center gap-1 text-[11px] font-bold uppercase tracking-wide text-slate-500">
              <FiX strokeWidth={3} aria-hidden /> No generic found
            </div>
            <div className="mt-0.5 text-sm text-slate-600">No Jan Aushadhi medicine with the same salt, strength and form. Keep as prescribed.</div>
          </div>
        )}
      </div>

      {ready && i.compared && (
        <div className="mt-2 flex flex-wrap items-center justify-between gap-2 px-1 text-sm">
          <span className="text-xs text-slate-500">{quantityText(i) || 'per pack'}</span>
          <span className="rounded-full bg-emerald-600 px-3 py-0.5 font-bold text-white">
            You save {rupees(i.saving)} ({i.savingPercent}%)
          </span>
        </div>
      )}
    </li>
  )
}

function WorkspaceLink({ enabled, to, href, primary, children }) {
  const cls = `inline-flex h-10 items-center gap-1.5 rounded-xl px-4 text-sm font-semibold ${
    primary ? 'bg-brand text-white hover:bg-brand-dark' : 'border border-slate-300 bg-white text-slate-700 hover:bg-slate-50'
  }`
  if (!enabled)
    return (
      <span className={`${cls} cursor-not-allowed opacity-50`} aria-disabled="true">
        {children}
      </span>
    )
  return href ? (
    <a href={href} className={cls}>
      {children}
    </a>
  ) : (
    <Link to={to} className={cls}>
      {children}
    </Link>
  )
}

function Total({ label, value, sub, cls }) {
  return (
    <div className="rounded-2xl border border-slate-200 bg-white p-4 shadow-sm">
      <div className="text-sm text-slate-500">{label}</div>
      <div className={`mt-1 text-[26px] font-extrabold leading-tight ${cls}`}>{value}</div>
      <div className="text-xs text-slate-500">{sub}</div>
    </div>
  )
}

function EmptyWorkspace({ pending }) {
  return (
    <section className="flex min-h-0 flex-col justify-center gap-5 rounded-2xl border border-dashed border-slate-300 bg-white/60 p-8">
      <div>
        <h1 className="text-2xl font-extrabold tracking-tight">Your savings will appear here</h1>
        <p className="mt-1 text-slate-600">
          {pending ? 'Confirm the medicines in the chat and I’ll start.' : 'Send a prescription photo, or type the medicines you take, in the chat.'}
        </p>
      </div>
      <ol className="grid gap-3 sm:grid-cols-2">
        {STEPS.map((s) => (
          <li key={s.index} className="flex gap-3 rounded-xl border border-slate-200 bg-white p-3">
            <span className="flex h-7 w-7 shrink-0 items-center justify-center rounded-full bg-brand-soft text-sm font-bold text-brand">{s.index}</span>
            <div>
              <div className="text-sm font-semibold">{s.title}</div>
              <div className="text-xs text-slate-500">{s.waiting}</div>
            </div>
          </li>
        ))}
      </ol>
      <p className="text-xs text-slate-500">{DISCLAIMER} Generic names and prices come from the official Jan Aushadhi list.</p>
    </section>
  )
}
