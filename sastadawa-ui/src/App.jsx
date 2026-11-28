import { Route, Routes, Link, useLocation } from 'react-router-dom'
import Header from './components/Header.jsx'
import Footer from './components/Footer.jsx'
import AgentChat from './pages/AgentChat.jsx'
import Processing from './pages/Processing.jsx'
import Result from './pages/Result.jsx'
import Catalog from './pages/Catalog.jsx'
import Reports from './pages/Reports.jsx'

export default function App() {
  const location = useLocation()
  return (
    <div className="flex min-h-screen flex-col">
      <Header />
      <main className="mx-auto w-full max-w-[1440px] flex-1 px-4 py-6 sm:px-6 sm:py-8">
        <Routes>
          <Route path="/" element={<AgentChat key={location.key} />} />
          <Route path="/processing/:id" element={<Processing />} />
          <Route path="/result/:id" element={<Result />} />
          <Route path="/catalog" element={<Catalog />} />
          <Route path="/reports" element={<Reports />} />
          <Route
            path="*"
            element={
              <div className="py-20 text-center">
                <p className="text-lg font-semibold">Page not found</p>
                <Link to="/" className="mt-2 inline-block text-brand underline">
                  Start a new scan
                </Link>
              </div>
            }
          />
        </Routes>
      </main>
      <Footer />
    </div>
  )
}
