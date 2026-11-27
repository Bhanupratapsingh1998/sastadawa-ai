import { useEffect, useRef, useState } from 'react'
import { Link, useNavigate, useParams } from 'react-router-dom'
import { FiAlertCircle, FiRefreshCw } from 'react-icons/fi'
import { StepsPanel } from '../components/StepCard.jsx'
import PrescriptionCard from '../components/PrescriptionCard.jsx'
import { api, scanPhotos } from '../api.js'

/** Live view of the agent's 4 steps, streamed from the server (SSE). Moves to the result when done. */
export default function Processing() {
  const { id } = useParams()
  const navigate = useNavigate()
  const [steps, setSteps] = useState({})
  const [error, setError] = useState('')
  const [elapsed, setElapsed] = useState(0)
  const startedAt = useRef(null)
  const finished = useRef(false)

  useEffect(() => {
    finished.current = false
    const es = new EventSource(api.streamUrl(id))

    es.onmessage = (e) => {
      const s = JSON.parse(e.data)
      if (startedAt.current === null) startedAt.current = s.time
      setSteps((prev) => ({ ...prev, [s.index]: s }))
    }
    es.addEventListener('done', () => {
      finished.current = true
      es.close()
      // a short pause so the last tick is visible
      setTimeout(() => navigate(`/result/${id}`, { replace: true }), 600)
    })
    es.addEventListener('error', (e) => {
      if (!e.data) return // connection error, handled by onerror
      finished.current = true
      es.close()
      setError(JSON.parse(e.data).message)
    })
    es.onerror = () => {
      if (finished.current) return
      // The stream dropped (or the scan is unknown). Ask the server where the scan is.
      api
        .result(id)
        .then((r) => {
          if (r.status === 'done') {
            finished.current = true
            es.close()
            navigate(`/result/${id}`, { replace: true })
          } else if (r.status === 'error') {
            finished.current = true
            es.close()
            setError(r.message)
          }
        })
        .catch(() => {
          finished.current = true
          es.close()
          setError('This scan was not found. It may have expired after a server restart.')
        })
    }
    return () => es.close()
  }, [id, navigate])

  useEffect(() => {
    const t0 = Date.now()
    const t = setInterval(() => {
      if (!finished.current) setElapsed(Date.now() - (startedAt.current ?? t0))
    }, 100)
    return () => clearInterval(t)
  }, [])

  const current = Object.values(steps).filter((s) => s.status === 'done').length

  return (
    <div className="grid grid-cols-1 gap-6 lg:grid-cols-[380px_minmax(0,1fr)]">
      <div className="flex flex-col gap-5">
        <PrescriptionCard scanId={id} photo={scanPhotos.get(id)} reading={!error} />
        <StepsPanel steps={steps} elapsedMs={elapsed} failed={!!error} extractedJson={steps[1]?.data} />
      </div>

      <div>
        <h1 className="text-2xl font-extrabold tracking-tight">{error ? 'Scan stopped' : 'Processing'}</h1>
        <p className="mt-1 text-slate-600">
          {error ? 'The agent could not finish this prescription.' : `Step ${Math.min(current + 1, 4)} of 4 · the AI agent is working on your prescription`}
        </p>

        {error ? (
          <div role="alert" className="mt-6 rounded-2xl border border-red-200 bg-red-50 p-5">
            <div className="flex items-start gap-3 text-red-800">
              <FiAlertCircle className="mt-0.5 shrink-0 text-xl" aria-hidden />
              <div>
                <p className="font-semibold">{error}</p>
                {/no medicines|could not read|invalid json/i.test(error) && (
                  <p className="mt-1 text-sm text-red-700">Try a clearer, well-lit photo where the medicine names are readable.</p>
                )}
              </div>
            </div>
            <Link to="/" className="mt-4 inline-flex items-center gap-2 rounded-xl bg-brand px-4 py-2.5 text-sm font-semibold text-white hover:bg-brand-dark">
              <FiRefreshCw aria-hidden /> Try another photo
            </Link>
          </div>
        ) : (
          <ReportSkeleton />
        )}
      </div>
    </div>
  )
}

function ReportSkeleton() {
  return (
    <div className="mt-6 animate-pulse" aria-hidden>
      <div className="grid grid-cols-2 gap-4 xl:grid-cols-4">
        {[0, 1, 2, 3].map((i) => (
          <div key={i} className={`h-[92px] rounded-2xl ${i === 2 ? 'bg-teal-100' : 'border border-slate-200 bg-white'}`} />
        ))}
      </div>
      <div className="mt-5 rounded-2xl border border-slate-200 bg-white p-5">
        <div className="h-4 w-56 rounded bg-slate-200" />
        {[0, 1, 2].map((i) => (
          <div key={i} className="mt-6 flex items-center gap-4">
            <div className="h-3 w-1/4 rounded bg-slate-200" />
            <div className="h-3 w-1/5 rounded bg-slate-100" />
            <div className="ml-auto h-2 w-1/4 rounded bg-red-100" />
          </div>
        ))}
      </div>
    </div>
  )
}
