import { useState } from 'react'
import { FiExternalLink, FiMapPin, FiNavigation, FiSearch } from 'react-icons/fi'
import { quantityText } from './SavingsTable.jsx'
import { rupees } from '../format.js'

const PLACE_KEY = 'sastadawa.kendraPlace'
const OFFICIAL_LOCATOR = 'https://janaushadhi.gov.in/locate-kendra'

/**
 * "Buy these generics near you": a map of Jan Aushadhi Kendras near the user's location or pincode. Nothing is located until the user asks; the location goes only to
 * Google Maps (for the map), never to the SastaDawa server.
 */
/** One generic to ask for at the Kendra (a row in the single "Ask for" card). */
function AskRow({ item: i }) {
  const qty = quantityText(i)
  return (
    <li className="flex flex-wrap items-center gap-x-4 gap-y-1 px-4 py-3">
      <div className="min-w-0 flex-1">
        <div className="flex flex-wrap items-center gap-2">
          <span className="font-bold text-teal-900">{i.generic}</span>
          {i.formLabel && <span className="rounded bg-white px-1.5 py-0.5 text-[11px] font-semibold text-teal-800">{i.formLabel}</span>}
        </div>
        <div className="mt-0.5 text-xs text-slate-600">
          {[i.salt, i.strength].filter(Boolean).join(' ')} · instead of {i.prescribed}
          {i.drugCode && <span className="ml-1 font-medium text-emerald-700">· code {i.drugCode}</span>}
        </div>
      </div>
      {qty && <div className="text-sm font-semibold text-slate-700">{qty}</div>}
      <div className="w-20 text-right font-bold text-emerald-700">{rupees(i.genericCost)}</div>
    </li>
  )
}

export default function NearbyKendras({ items }) {
  const matched = items.filter((i) => i.matched)
  const [place, setPlace] = useState(() => localStorage.getItem(PLACE_KEY) ?? '')
  const [query, setQuery] = useState(null) // what the map shows: "28.61,77.21" or "110001"
  const [label, setLabel] = useState('')
  const [locating, setLocating] = useState(false)
  const [error, setError] = useState('')

  const useMyLocation = () => {
    setError('')
    if (!navigator.geolocation) return setError('This browser can’t share your location. Enter your pincode or city instead.')
    setLocating(true)
    navigator.geolocation.getCurrentPosition(
      (pos) => {
        setLocating(false)
        setQuery(`${pos.coords.latitude.toFixed(5)},${pos.coords.longitude.toFixed(5)}`)
        setLabel('your location')
      },
      (err) => {
        setLocating(false)
        setError(
          err.code === err.PERMISSION_DENIED
            ? 'Location permission was denied. Enter your pincode or city instead.'
            : 'Couldn’t get your location (on a phone this needs https). Enter your pincode or city instead.',
        )
      },
      { enableHighAccuracy: false, timeout: 10000, maximumAge: 300000 },
    )
  }

  const searchPlace = (e) => {
    e.preventDefault()
    const p = place.trim()
    if (!p) return
    localStorage.setItem(PLACE_KEY, p)
    setError('')
    setQuery(p)
    setLabel(p)
  }

  const search = query ? `Jan Aushadhi Kendra near ${query}` : ''
  const embedUrl = `https://www.google.com/maps?q=${encodeURIComponent(search)}&z=14&output=embed`
  const mapsUrl = `https://www.google.com/maps/search/?api=1&query=${encodeURIComponent(search)}`

  if (matched.length === 0) return null

  return (
    <section id="buy-nearby" className="scroll-mt-24 rounded-2xl border border-slate-200 bg-white p-5 shadow-sm">
      <h2 className="flex items-center gap-2 text-base font-bold">
        <FiMapPin className="text-brand" aria-hidden /> Buy these generics near you
      </h2>
      <p className="mt-0.5 text-sm text-slate-600">
        Find a Jan Aushadhi Kendra near you to buy these medicines.
      </p>

      <div className="mt-4 overflow-hidden rounded-xl border border-teal-200 bg-brand-soft">
        <div className="flex items-center justify-between gap-2 border-b border-teal-200 px-4 py-2.5">
          <h3 className="text-sm font-bold text-teal-900">Ask for these Jan Aushadhi generic medicines</h3>
          <span className="text-xs text-teal-800">
            {matched.length} medicine{matched.length === 1 ? '' : 's'}
          </span>
        </div>
        <ul className="divide-y divide-teal-100">
          {matched.map((i, k) => (
            <AskRow key={k} item={i} />
          ))}
        </ul>
      </div>

      <div className="mt-5">
        <div className="min-w-0">
          <div className="flex flex-wrap gap-2">
            <button
              type="button"
              onClick={useMyLocation}
              disabled={locating}
              className="flex h-10 items-center gap-2 rounded-xl bg-brand px-4 text-sm font-bold text-white hover:bg-brand-dark disabled:opacity-60"
            >
              <FiNavigation aria-hidden /> {locating ? 'Finding you…' : 'Use my location'}
            </button>
            <form onSubmit={searchPlace} className="flex min-w-0 flex-1 gap-2">
              <label htmlFor="kendra-place" className="sr-only">
                Pincode or city
              </label>
              <input
                id="kendra-place"
                value={place}
                onChange={(e) => setPlace(e.target.value)}
                placeholder="or pincode / city, e.g. 110001"
                className="h-10 min-w-0 flex-1 rounded-xl border border-slate-300 px-3 text-sm outline-none focus:border-brand focus:ring-2 focus:ring-teal-100"
              />
              <button className="flex h-10 items-center gap-1.5 rounded-xl border border-slate-300 bg-white px-3 text-sm font-semibold hover:bg-slate-50">
                <FiSearch aria-hidden /> Search
              </button>
            </form>
          </div>

          {error && <p className="mt-2 text-sm text-amber-800">{error}</p>}

          {query ? (
            <>
              <iframe
                key={query}
                title={`Jan Aushadhi Kendras near ${label}`}
                src={embedUrl}
                className="mt-3 h-80 w-full rounded-xl border border-slate-200"
                loading="lazy"
                referrerPolicy="no-referrer-when-downgrade"
              />
              <div className="mt-2 flex flex-wrap gap-x-4 gap-y-1 text-sm">
                <a href={mapsUrl} target="_blank" rel="noreferrer" className="inline-flex items-center gap-1 font-semibold text-brand hover:underline">
                  Open in Google Maps (directions) <FiExternalLink aria-hidden />
                </a>
                <a href={OFFICIAL_LOCATOR} target="_blank" rel="noreferrer" className="inline-flex items-center gap-1 font-semibold text-brand hover:underline">
                  Official Kendra locator <FiExternalLink aria-hidden />
                </a>
              </div>
            </>
          ) : (
            <div className="mt-3 flex flex-col items-center justify-center rounded-xl border border-dashed py-5 border-slate-300 bg-slate-50 px-4 text-center text-sm text-slate-500">
              <FiMapPin className="mb-2 text-2xl text-slate-400" aria-hidden />
              Use your location or enter a pincode to see Jan Aushadhi Kendras on the map.
              <a href={OFFICIAL_LOCATOR} target="_blank" rel="noreferrer" className="mt-2 inline-flex items-center gap-1 font-semibold text-brand hover:underline">
                Or use the official Kendra locator <FiExternalLink aria-hidden />
              </a>
            </div>
          )}
          <p className="mt-2 text-xs text-slate-400">
            Your location is used only to show the map (via Google Maps). SastaDawa doesn’t save it. Check stock with the Kendra before you go.
          </p>
        </div>
      </div>
    </section>
  )
}
