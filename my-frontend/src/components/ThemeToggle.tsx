import { Moon, Sun } from 'lucide-react'
import { useEffect, useState } from 'react'

const getSystemPrefersDark = () =>
  typeof window !== 'undefined' && window.matchMedia('(prefers-color-scheme: dark)').matches

const readStoredScheme = (): 'light' | 'dark' | null => {
  try {
    const val = localStorage.getItem('color-scheme')
    return val === 'light' || val === 'dark' ? val : null
  } catch {
    return null
  }
}

const ThemeToggle = () => {
  const [stored, setStored] = useState<'light' | 'dark' | null>(() => readStoredScheme())
  const [systemDark, setSystemDark] = useState<boolean>(() => getSystemPrefersDark())

  useEffect(() => {
    const mq = window.matchMedia('(prefers-color-scheme: dark)')
    const onSystemChange = (e: MediaQueryListEvent) => setSystemDark(e.matches)
    const onStorage = (e: StorageEvent) => {
      if (e.key === 'color-scheme') setStored(readStoredScheme())
    }
    mq.addEventListener('change', onSystemChange)
    window.addEventListener('storage', onStorage)
    return () => {
      mq.removeEventListener('change', onSystemChange)
      window.removeEventListener('storage', onStorage)
    }
  }, [])

  const effectiveDark = stored ? stored === 'dark' : systemDark

  const handleToggle = () => {
    const target: 'light' | 'dark' = effectiveDark ? 'light' : 'dark'
    const sys: 'light' | 'dark' = systemDark ? 'dark' : 'light'
    const meta = document.querySelector('meta[name="color-scheme"]')

    if (target === sys) {
      try {
        localStorage.removeItem('color-scheme')
      } catch {
        // ignore storage restrictions
      }
      setStored(null)
      if (meta) meta.setAttribute('content', 'light dark')
    } else {
      try {
        localStorage.setItem('color-scheme', target)
      } catch {
        // ignore storage restrictions
      }
      setStored(target)
      if (meta) meta.setAttribute('content', target)
    }
  }

  return (
    <button
      type="button"
      className="icon-btn"
      onClick={handleToggle}
      aria-label={effectiveDark ? 'Switch to light theme' : 'Switch to dark theme'}
    >
      {effectiveDark ? <Sun size={16} aria-hidden="true" /> : <Moon size={16} aria-hidden="true" />}
      <span>{effectiveDark ? 'Light' : 'Dark'}</span>
    </button>
  )
}

export default ThemeToggle
