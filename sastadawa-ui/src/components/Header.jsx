import { useEffect, useState } from 'react'
import { Link, NavLink, useLocation } from 'react-router-dom'
import { FiPlus } from 'react-icons/fi'
import { LogoTile } from './AgentLogo.jsx'
import { api, currentScan } from '../api.js'

/** Scans returns to the current scan (if any) until the user starts a New scan. */
const nav = (current) => [
  { to: current ? `/result/${current}` : '/', label: 'Scans', match: (p) => p === '/' || p.startsWith('/processing') || p.startsWith('/result') },
  { to: '/catalog', label: 'Medicine catalog', match: (p) => p.startsWith('/catalog') },
  { to: '/reports', label: 'Reports', match: (p) => p.startsWith('/reports') },
]

export default function Header() {
  const { pathname } = useLocation()
  const [online, setOnline] = useState(null)
  const [current, setCurrent] = useState(currentScan.get)
  useEffect(() => currentScan.subscribe(setCurrent), [])
  const NAV = nav(current)

  useEffect(() => {
    let alive = true
    const check = () =>
      api
        .health()
        .then(() => alive && setOnline(true))
        .catch(() => alive && setOnline(false))
    check()
    const t = setInterval(check, 20000)
    return () => {
      alive = false
      clearInterval(t)
    }
  }, [])

  return (
    <header className="sticky top-0 z-20 border-b border-slate-200 bg-white/95 backdrop-blur">
      <div className="mx-auto flex h-16 max-w-[1440px] items-center gap-3 px-4 sm:px-6">
        <Link to={NAV[0].to} className="flex items-center gap-3">
          <LogoTile size={38} />
          <span className="text-[17px] font-extrabold tracking-tight">SastaDawa AI</span>
          <span className="hidden rounded-full border border-violet-200 bg-violet-50 px-2 py-0.5 text-[11px] font-bold text-violet-700 sm:inline">
            AI Agent
          </span>
        </Link>
        <span className="hidden h-5 w-px bg-slate-200 lg:block" />
        <span className="hidden text-sm text-slate-500 lg:block">Generic Medicine Saver</span>

        <nav className="ml-2 hidden items-center gap-1 md:flex md:ml-6">
          {NAV.map((n) => (
            <NavLink
              key={n.to}
              to={n.to}
              className={`rounded-lg px-3.5 py-2 text-sm font-medium transition-colors ${
                n.match(pathname) ? 'bg-slate-100 text-ink' : 'text-slate-600 hover:bg-slate-50 hover:text-ink'
              }`}
            >
              {n.label}
            </NavLink>
          ))}
        </nav>

        <div className="ml-auto flex items-center gap-3">
          <StatusPill online={online} />
          {pathname !== '/' && (
            <Link
              to="/"
              onClick={() => currentScan.clear()}
              className="flex items-center gap-1.5 rounded-xl bg-ink px-3.5 py-2.5 text-sm font-semibold text-white hover:bg-slate-800"
            >
              <FiPlus aria-hidden /> <span className="hidden sm:inline">New scan</span>
            </Link>
          )}
        </div>
      </div>

      {/* Mobile nav */}
      <nav className="flex gap-1 overflow-x-auto border-t border-slate-100 px-3 py-1.5 md:hidden">
        {NAV.map((n) => (
          <NavLink
            key={n.to}
            to={n.to}
            className={`whitespace-nowrap rounded-lg px-3 py-1.5 text-sm font-medium ${
              n.match(pathname) ? 'bg-slate-100 text-ink' : 'text-slate-600'
            }`}
          >
            {n.label}
          </NavLink>
        ))}
      </nav>
    </header>
  )
}

function StatusPill({ online }) {
  if (online === null) return null
  return online ? (
    <span className="flex items-center gap-1.5 rounded-full border border-emerald-200 bg-emerald-50 px-2.5 py-1 text-xs font-semibold text-emerald-700">
      <span className="h-1.5 w-1.5 rounded-full bg-emerald-500" /> Agent online
    </span>
  ) : (
    <span className="flex items-center gap-1.5 rounded-full border border-red-200 bg-red-50 px-2.5 py-1 text-xs font-semibold text-red-700">
      <span className="h-1.5 w-1.5 rounded-full bg-red-500" /> Server offline
    </span>
  )
}
