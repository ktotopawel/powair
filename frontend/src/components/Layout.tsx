import { Link, NavLink, Outlet } from 'react-router'

const navLinkClass = ({ isActive }: { isActive: boolean }) =>
  `flex min-h-11 items-center rounded-md px-3 text-sm font-semibold ${
    isActive ? 'bg-spruce-soft text-spruce-dark' : 'text-muted hover:bg-haze hover:text-ink'
  }`

export function Layout() {
  return (
    <div className="flex min-h-screen flex-col">
      <header className="border-b border-rule bg-paper">
        <div className="mx-auto flex max-w-5xl items-center justify-between gap-4 px-4 py-2">
          <Link to="/" className="flex min-h-11 items-center text-lg font-bold tracking-tight text-spruce">
            PowAir
          </Link>
          <nav className="flex gap-1">
            <NavLink to="/stations" className={navLinkClass}>
              Stations
            </NavLink>
          </nav>
        </div>
      </header>

      <main className="mx-auto w-full max-w-5xl flex-1 px-4 py-6 sm:py-10">
        <Outlet />
      </main>

      <footer className="border-t border-rule bg-paper">
        <div className="mx-auto max-w-5xl px-4 py-4 text-xs text-muted">
          Data source:{' '}
          <a
            href="https://powietrze.gios.gov.pl/"
            target="_blank"
            rel="noreferrer"
            className="font-semibold text-ink underline underline-offset-2 hover:text-spruce"
          >
            Główny Inspektorat Ochrony Środowiska (GIOŚ)
          </a>
          . Current readings are unverified data.
        </div>
      </footer>
    </div>
  )
}
