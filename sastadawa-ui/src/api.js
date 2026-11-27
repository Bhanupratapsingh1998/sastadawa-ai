import axios from 'axios'

const http = axios.create({ baseURL: '/api' })

/** Turns any API error into a message the UI can show as-is. */
export function errorMessage(err, fallback = 'Something went wrong. Please try again.') {
  if (err?.response?.data?.message) return err.response.data.message
  if (err?.response?.status === 413) return 'The photo is larger than 5 MB. Please upload a smaller image.'
  if (err?.code === 'ERR_NETWORK') return 'Cannot reach the SastaDawa server. Is the backend running on port 8080?'
  return fallback
}

export const api = {
  health: () => http.get('/health').then((r) => r.data),

  startScan: (file) => {
    const form = new FormData()
    form.append('image', file)
    return http.post('/scan', form).then((r) => r.data.scanId)
  },

  /** Resolves with { status: 'done', result } | { status: 'running' } | { status: 'error', message }. */
  result: (id) =>
    http
      .get(`/scan/${id}/result`, { validateStatus: (s) => [200, 202, 422].includes(s) })
      .then((r) =>
        r.status === 200 ? { status: 'done', result: r.data } : r.status === 202 ? { status: 'running' } : r.data,
      ),

  emailReport: (id, email) => http.post(`/scan/${id}/email`, { email }).then((r) => r.data),
  /** Saved reports: [{ key, prescriptionDay, dateFromPrescription, scanCount, firstScannedAt, lastScannedAt, result }] */
  reports: () => http.get('/scans').then((r) => r.data),
  deleteReport: (id) => http.delete(`/scans/${id}`),

  streamUrl: (id) => `/api/scan/${id}/stream`,
  pdfUrl: (id) => `/api/scan/${id}/report.pdf`,

  medicines: (q, category) => http.get('/medicines', { params: { q, category } }).then((r) => r.data),
  addMedicine: (m) => http.post('/medicines', m).then((r) => r.data),
  updateMedicine: (id, m) => http.put(`/medicines/${id}`, m).then((r) => r.data),
  deleteMedicine: (id) => http.delete(`/medicines/${id}`),
  uploadCsv: (file, replace) => {
    const form = new FormData()
    form.append('file', file)
    form.append('replace', String(replace))
    return http.post('/medicines/upload', form).then((r) => r.data)
  },
}

/** Photo previews of scans started in this tab (object URLs), so the workspace can show the prescription. */
export const scanPhotos = new Map()

/**
 * The scan the user is working on. The Scans tab returns to it until the user starts a New scan,
 * so switching to Catalog or Reports (or reloading) doesn't lose the result.
 */
const CURRENT_KEY = 'sastadawa.currentScan'
const listeners = new Set()
export const currentScan = {
  get: () => localStorage.getItem(CURRENT_KEY),
  set: (id) => {
    localStorage.setItem(CURRENT_KEY, id)
    listeners.forEach((l) => l(id))
  },
  clear: () => {
    localStorage.removeItem(CURRENT_KEY)
    listeners.forEach((l) => l(null))
  },
  subscribe: (l) => {
    listeners.add(l)
    return () => listeners.delete(l)
  },
}
