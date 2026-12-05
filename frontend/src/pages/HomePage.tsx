import { Link } from 'react-router'

export function HomePage() {
  return (
    <section className="space-y-3">
      <h1 className="text-2xl font-bold tracking-tight">Air quality in Poland</h1>
      <p className="text-muted">Browse GIOŚ monitoring stations, current readings and measurement history.</p>
      <Link to="/stations" className="inline-flex min-h-11 items-center rounded-md bg-spruce px-4 text-sm font-semibold text-paper hover:bg-spruce-dark">
        Browse stations
      </Link>
    </section>
  )
}
