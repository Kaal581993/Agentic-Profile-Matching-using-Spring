import {
  Outlet,
  createRootRoute,
  createRoute,
  createRouter,
} from '@tanstack/react-router'
import Navbar from './components/Navbar'
import { SessionProvider } from './context/SessionContext'
import CandidateDetailPage from './pages/CandidateDetailPage'
import ComparePage from './pages/ComparePage'
import ResumesPage from './pages/ResumesPage'
import ScreeningPage from './pages/ScreeningPage'
import TracesPage from './pages/TracesPage'

const RootLayout = () => {
  return (
    <SessionProvider>
      <div className="app-shell">
        <Navbar />
        <main className="main-content">
          <Outlet />
        </main>
        <footer className="site-footer">
          TalentMatch AI &middot; Spring Boot 4.2.1 + Spring AI 2.1.1 + LangGraph4j + React 19 +
          TanStack Router
        </footer>
      </div>
    </SessionProvider>
  )
}

const rootRoute = createRootRoute({
  component: RootLayout,
})

const indexRoute = createRoute({
  getParentRoute: () => rootRoute,
  path: '/',
  component: ScreeningPage,
})

const compareRoute = createRoute({
  getParentRoute: () => rootRoute,
  path: '/compare',
  component: ComparePage,
})

const candidateDetailRoute = createRoute({
  getParentRoute: () => rootRoute,
  path: '/candidates/$candidateId',
  component: CandidateDetailPage,
})

const resumesRoute = createRoute({
  getParentRoute: () => rootRoute,
  path: '/resumes',
  component: ResumesPage,
})

const tracesRoute = createRoute({
  getParentRoute: () => rootRoute,
  path: '/traces',
  component: TracesPage,
})

const routeTree = rootRoute.addChildren([
  indexRoute,
  resumesRoute,
  compareRoute,
  candidateDetailRoute,
  tracesRoute,
])

export const router = createRouter({
  routeTree,
  defaultPreload: 'intent',
})

declare module '@tanstack/react-router' {
  interface Register {
    router: typeof router
  }
}
