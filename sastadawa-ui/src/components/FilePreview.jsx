import { useEffect, useState } from 'react'
import { FiExternalLink, FiFileText } from 'react-icons/fi'
import { api, scanPhotos } from '../api.js'

/**
 * Shows the prescription the user uploaded: an image inline, a PDF in the browser's PDF viewer.
 * Uses the in-tab copy when there is one (instant), otherwise the server copy (works after a reload).
 */
export default function FilePreview({ scanId, local, height = 'h-56' }) {
  const inTab = local ?? scanPhotos.get(scanId) ?? null
  const [server, setServer] = useState(null) // { scanId, url, type } from the server, when there is no in-tab copy

  useEffect(() => {
    if (inTab) return
    // Ask the server what was uploaded (image or PDF) without downloading it
    let alive = true
    fetch(api.fileUrl(scanId), { method: 'HEAD' })
      .then((res) => {
        if (alive && res.ok) setServer({ scanId, url: api.fileUrl(scanId), type: res.headers.get('content-type') ?? '' })
      })
      .catch(() => {})
    return () => {
      alive = false
    }
  }, [scanId, inTab])

  const file = inTab ?? (server?.scanId === scanId ? server : null)
  if (!file) return null
  const isPdf = file.type?.includes('pdf')

  return (
    <div>
      {isPdf ? (
        <iframe
          src={`${file.url}#toolbar=0&navpanes=0&view=FitH`}
          title="Uploaded prescription (PDF)"
          className={`${height} w-full rounded-xl border border-slate-200 bg-slate-50`}
        />
      ) : (
        <a href={file.url} target="_blank" rel="noreferrer" title="Open full size">
          <img
            src={file.url}
            alt="Uploaded prescription"
            className={`${height} w-full rounded-xl border border-slate-200 bg-slate-50 object-contain`}
          />
        </a>
      )}
      <a
        href={file.url}
        target="_blank"
        rel="noreferrer"
        className="mt-1.5 inline-flex items-center gap-1.5 text-xs font-medium text-brand hover:underline"
      >
        {isPdf ? <FiFileText aria-hidden /> : null}
        Open uploaded {isPdf ? 'PDF' : 'photo'} <FiExternalLink aria-hidden />
      </a>
    </div>
  )
}
