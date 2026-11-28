import { Link } from 'react-router-dom'
import { FiExternalLink } from 'react-icons/fi'
import { LogoTile } from './AgentLogo.jsx'
import { DISCLAIMER } from '../format.js'

const OFFICIAL_LIST = 'https://janaushadhi.gov.in/product-portfolio/product-mrp-list'
const KENDRA_LOCATOR = 'https://janaushadhi.gov.in/locate-kendra'

/** Site footer: what the app does, quick links, where the prices come from, and the medical / affiliation notes. */
export default function Footer() {
  const link = 'text-slate-600 hover:text-brand'
  return (
    <footer className="mt-10 border-t border-slate-200 bg-white">
      <div className="mx-auto grid max-w-[1440px] gap-8 px-4 py-8 sm:px-6 md:grid-cols-[1.4fr_1fr_1.4fr]">
        <div>
          <div className="flex items-center gap-2.5">
            <LogoTile size={34} />
            <span className="text-lg font-extrabold tracking-tight">SastaDawa AI</span>
          </div>
          <p className="mt-3 max-w-sm text-sm text-slate-600">
            An AI agent that reads your prescription and finds Jan Aushadhi generic medicines with the same salt, strength and form, so you pay less for the
            same treatment.
          </p>
        </div>

        <nav aria-label="Footer">
          <h2 className="text-xs font-bold uppercase tracking-wide text-slate-500">Explore</h2>
          <ul className="mt-3 flex flex-col gap-2 text-sm">
            <li><Link to="/" className={link}>Check a prescription</Link></li>
            <li><Link to="/catalog" className={link}>Medicine catalog</Link></li>
            <li><Link to="/catalog?view=official" className={link}>Official Jan Aushadhi list</Link></li>
            <li><Link to="/reports" className={link}>Saved reports</Link></li>
          </ul>
        </nav>

        <div>
          <h2 className="text-xs font-bold uppercase tracking-wide text-slate-500">Where the prices come from</h2>
          <ul className="mt-3 flex flex-col gap-2 text-sm">
            <li>
              <a href={OFFICIAL_LIST} target="_blank" rel="noreferrer" className={`inline-flex items-center gap-1 ${link}`}>
                Jan Aushadhi Product &amp; MRP List <FiExternalLink aria-hidden className="text-xs" />
              </a>
            </li>
            <li>
              <a href={KENDRA_LOCATOR} target="_blank" rel="noreferrer" className={`inline-flex items-center gap-1 ${link}`}>
                Find a Jan Aushadhi Kendra <FiExternalLink aria-hidden className="text-xs" />
              </a>
            </li>
          </ul>
          <p className="mt-3 rounded-xl border border-amber-200 bg-amber-50 px-3 py-2 text-xs text-amber-800">{DISCLAIMER}</p>
        </div>
      </div>

      <div className="border-t border-slate-100">
        <div className="mx-auto flex max-w-[1440px] flex-col gap-1 px-4 py-4 text-xs text-slate-500 sm:flex-row sm:items-center sm:justify-between sm:px-6">
          <span>© 2026 SastaDawa AI · Built for the HashStudioz AI Agents Hackathon</span>
          <span>An independent project, not affiliated with PMBJP or the Government of India.</span>
        </div>
      </div>
    </footer>
  )
}
