import { useRef, useState } from 'react'
import { Link, useNavigate } from 'react-router-dom'
import { FiAlertCircle, FiArrowRight, FiCamera, FiImage, FiShield, FiX } from 'react-icons/fi'
import { LogoTile } from '../components/AgentLogo.jsx'
import { STEPS } from '../components/StepCard.jsx'
import { api, currentScan, errorMessage, scanPhotos } from '../api.js'
import { DISCLAIMER } from '../format.js'

const MAX_BYTES = 5 * 1024 * 1024

export default function Upload() {
  const [file, setFile] = useState(null)
  const [preview, setPreview] = useState(null)
  const [error, setError] = useState('')
  const [busy, setBusy] = useState(false)
  const [dragging, setDragging] = useState(false)
  const cameraInput = useRef(null)
  const galleryInput = useRef(null)
  const navigate = useNavigate()
  const lastScan = currentScan.get()

  const pick = (f) => {
    setError('')
    if (!f) return
    if (!f.type.startsWith('image/')) return setError('Please choose an image (JPG, PNG or WEBP).')
    if (f.size > MAX_BYTES) return setError('The photo is larger than 5 MB. Please upload a smaller image.')
    if (preview) URL.revokeObjectURL(preview)
    setFile(f)
    setPreview(URL.createObjectURL(f))
  }

  const clear = () => {
    if (preview) URL.revokeObjectURL(preview)
    setFile(null)
    setPreview(null)
  }

  const submit = async (e) => {
    e.preventDefault()
    if (!file) return
    setBusy(true)
    setError('')
    try {
      const scanId = await api.startScan(file)
      scanPhotos.set(scanId, preview)
      currentScan.set(scanId)
      navigate(`/processing/${scanId}`)
    } catch (err) {
      setError(errorMessage(err))
      setBusy(false)
    }
  }

  return (
    <div className="mx-auto grid max-w-6xl grid-cols-1 gap-6 lg:grid-cols-[minmax(0,1fr)_380px]">
      <form onSubmit={submit} className="animate-fade-up">
        {lastScan && (
          <div className="mb-5 flex flex-wrap items-center justify-between gap-2 rounded-xl border border-teal-200 bg-teal-50 px-4 py-3 text-sm text-teal-900">
            <span>
              Your last scan <b>#{lastScan}</b> is saved.
            </span>
            <Link to={`/result/${lastScan}`} className="font-semibold text-brand underline">
              View result
            </Link>
          </div>
        )}
        <h1 className="text-2xl font-extrabold tracking-tight sm:text-[28px]">Find cheaper generics for your prescription</h1>
        <p className="mt-1 text-slate-600">
          One photo, no typing. The AI agent reads your medicines and compares them with Jan Aushadhi generics that have the same salt, strength and form.
        </p>

        <div className="mt-6 rounded-2xl border border-slate-200 bg-white p-5 shadow-sm sm:p-6">
          {preview ? (
            <div className="relative">
              <img src={preview} alt="Selected prescription" className="max-h-[420px] w-full rounded-xl border border-slate-200 bg-slate-50 object-contain" />
              <button
                type="button"
                onClick={clear}
                disabled={busy}
                className="absolute right-3 top-3 flex items-center gap-1 rounded-lg bg-white/95 px-3 py-1.5 text-sm font-semibold text-slate-700 shadow hover:bg-white"
              >
                <FiX aria-hidden /> Change photo
              </button>
              <p className="mt-2 text-xs text-slate-500">
                {file.name} · {(file.size / 1024 / 1024).toFixed(1)} MB
              </p>
            </div>
          ) : (
            <div
              onDragOver={(e) => {
                e.preventDefault()
                setDragging(true)
              }}
              onDragLeave={() => setDragging(false)}
              onDrop={(e) => {
                e.preventDefault()
                setDragging(false)
                pick(e.dataTransfer.files?.[0])
              }}
              className={`flex flex-col items-center rounded-xl border-2 border-dashed px-6 py-10 text-center transition-colors sm:py-14 ${
                dragging ? 'border-brand bg-brand-soft' : 'border-slate-300 bg-slate-50'
              }`}
            >
              <span className="flex h-14 w-14 items-center justify-center rounded-2xl bg-teal-100 text-2xl text-brand">
                <FiCamera aria-hidden />
              </span>
              <p className="mt-4 text-lg font-bold">Add a photo of the prescription</p>
              <p className="mt-1 text-sm text-slate-500">Clear, flat and well lit works best · JPG, PNG or WEBP up to 5 MB</p>
              <div className="mt-5 flex flex-wrap justify-center gap-3">
                <button
                  type="button"
                  onClick={() => cameraInput.current?.click()}
                  className="flex items-center gap-2 rounded-xl bg-brand px-4 py-2.5 text-sm font-semibold text-white hover:bg-brand-dark"
                >
                  <FiCamera aria-hidden /> Take photo
                </button>
                <button
                  type="button"
                  onClick={() => galleryInput.current?.click()}
                  className="flex items-center gap-2 rounded-xl border border-slate-300 bg-white px-4 py-2.5 text-sm font-semibold text-slate-700 hover:bg-slate-50"
                >
                  <FiImage aria-hidden /> Choose image
                </button>
              </div>
              <p className="mt-3 hidden text-xs text-slate-400 sm:block">or drag and drop it here</p>
            </div>
          )}
          {/* capture="environment" opens the back camera directly on phones */}
          <input ref={cameraInput} type="file" accept="image/*" capture="environment" className="hidden" onChange={(e) => pick(e.target.files?.[0])} />
          <input ref={galleryInput} type="file" accept="image/*" className="hidden" onChange={(e) => pick(e.target.files?.[0])} />

          {error && (
            <p role="alert" className="mt-4 flex items-start gap-2 rounded-xl border border-red-200 bg-red-50 px-3.5 py-2.5 text-sm text-red-700">
              <FiAlertCircle className="mt-0.5 shrink-0" aria-hidden /> {error}
            </p>
          )}

          <button
            type="submit"
            disabled={!file || busy}
            className="mt-5 flex h-13 w-full items-center justify-center gap-2 rounded-xl bg-brand px-5 py-3.5 text-base font-bold text-white shadow-sm transition-colors hover:bg-brand-dark disabled:cursor-not-allowed disabled:bg-slate-300"
          >
            {busy ? 'Uploading…' : 'Find cheaper generics'} {!busy && <FiArrowRight aria-hidden />}
          </button>
          <p className="mt-3 text-center text-xs text-slate-500">The photo is used only for this scan and is not stored.</p>
        </div>
      </form>

      <aside className="flex flex-col gap-4 lg:pt-[113px]">
        <section className="rounded-2xl bg-navy p-5 text-slate-100">
          <div className="flex items-center gap-3">
            <LogoTile size={38} dark />
            <div>
              <div className="flex items-center gap-2 font-bold">
                SastaDawa AI
                <span className="rounded-full border border-violet-700 bg-violet-950 px-2 py-0.5 text-[10.5px] font-bold text-violet-300">AI Agent</span>
              </div>
              <div className="text-xs text-slate-400">What happens after you upload</div>
            </div>
          </div>
          <ol className="mt-4 space-y-3">
            {STEPS.map((s) => (
              <li key={s.index} className="flex gap-3">
                <span className="flex h-6 w-6 shrink-0 items-center justify-center rounded-full border border-teal-700 bg-teal-950 text-xs font-bold text-teal-300">
                  {s.index}
                </span>
                <div>
                  <div className="text-sm font-semibold">{s.title}</div>
                  <div className="text-xs text-slate-400">{s.waiting}</div>
                </div>
              </li>
            ))}
          </ol>
        </section>

        <section className="rounded-2xl border border-slate-200 bg-white p-5 text-sm">
          <div className="flex items-center gap-2 font-bold">
            <FiShield className="text-brand" aria-hidden /> Why you can trust the result
          </div>
          <ul className="mt-2 space-y-1.5 text-slate-600">
            <li>• A generic is suggested only when the salt, strength, dosage form (tablet, capsule, syrup) and release type (plain, SR, DR) all match.</li>
            <li>• Generic names and prices come from the Jan Aushadhi catalog, never from the AI.</li>
            <li>• If there is no match, we say “No generic found” instead of guessing.</li>
          </ul>
        </section>

        <p className="rounded-xl border border-amber-200 bg-amber-50 px-4 py-3 text-xs leading-relaxed text-amber-800">{DISCLAIMER}</p>
      </aside>
    </div>
  )
}
