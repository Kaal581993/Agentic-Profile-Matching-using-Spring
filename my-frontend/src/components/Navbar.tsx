import { Link } from '@tanstack/react-router'
import { Activity, FilePlus2, GitCompare, SearchCheck, Sparkles } from 'lucide-react'
import { useSession } from '../context/SessionContext'
import ThemeToggle from './ThemeToggle'

const Navbar = () => {
  const { liveBackend } = useSession()

  return (
    <header className="site-header">
      <div className="header-inner">
        <Link to="/" className="brand">
          <span className="brand-mark" aria-hidden="true">
            <Sparkles size={18} />
          </span>
          <span>TalentMatch AI</span>
        </Link>

        <nav className="primary-nav" aria-label="Primary">
          <ul>
            <li>
              <Link to="/" className="nav-link" activeProps={{ 'aria-current': 'page' }} activeOptions={{ exact: true }}>
                <SearchCheck size={16} aria-hidden="true" />
                <span>Screening</span>
              </Link>
            </li>
            <li>
              <Link to="/resumes" className="nav-link" activeProps={{ 'aria-current': 'page' }}>
                <FilePlus2 size={16} aria-hidden="true" />
                <span>Resumes</span>
              </Link>
            </li>
            <li>
              <Link to="/compare" className="nav-link" activeProps={{ 'aria-current': 'page' }}>
                <GitCompare size={16} aria-hidden="true" />
                <span>Compare</span>
              </Link>
            </li>
            <li>
              <Link to="/traces" className="nav-link" activeProps={{ 'aria-current': 'page' }}>
                <Activity size={16} aria-hidden="true" />
                <span>Traces &amp; Evals</span>
              </Link>
            </li>
          </ul>
        </nav>

        <div className="header-actions">
          <span className="mode-pill">
            {liveBackend ? 'Live Spring API' : 'API Disconnected'}
          </span>
          <ThemeToggle />
        </div>
      </div>
    </header>
  )
}

export default Navbar
