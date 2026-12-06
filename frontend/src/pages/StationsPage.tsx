import type { FormEvent } from 'react'
import { Link, useLocation, useSearchParams } from 'react-router'
import { useStations, useVoivodeships } from '../api/stations.ts'
import type { StationFilters, StationSummary } from '../api/stations.ts'
import { Chevron } from '../components/Chevron.tsx'
import { SecondaryButton, StatePanel } from '../components/StatePanel.tsx'
import { InactiveBadge } from '../components/StatusBadge.tsx'
import { formatPlace, formatVoivodeship, pluralize } from '../lib/format.ts'
import { useDebouncedField } from '../lib/useDebouncedField.ts'

function readFilters(params: URLSearchParams): StationFilters {
  const page = Number(params.get('page'))
  return {
    q: params.get('q') ?? '',
    city: params.get('city') ?? '',
    voivodeship: params.get('voivodeship') ?? '',
    includeInactive: params.get('inactive') === '1',
    page: Number.isInteger(page) && page > 1 ? page - 1 : 0,
  }
}

function writeFilters(filters: StationFilters): URLSearchParams {
  const params = new URLSearchParams()
  if (filters.q) params.set('q', filters.q)
  if (filters.city) params.set('city', filters.city)
  if (filters.voivodeship) params.set('voivodeship', filters.voivodeship)
  if (filters.includeInactive) params.set('inactive', '1')
  if (filters.page > 0) params.set('page', String(filters.page + 1))
  return params
}

const fieldClass =
  'block min-h-11 w-full rounded-md border border-rule bg-paper px-3 text-base text-ink placeholder:text-muted/80 focus:border-spruce'

type ChangeFilters = (changes: Partial<StationFilters>, replace?: boolean) => void

export function StationsPage() {
  const [searchParams, setSearchParams] = useSearchParams()
  const filters = readFilters(searchParams)
  const stations = useStations(filters)

  const changeFilters: ChangeFilters = (changes, replace = false) => {
    setSearchParams(writeFilters({ ...filters, page: 0, ...changes }), { replace })
  }

  const clearFilters = () => setSearchParams(new URLSearchParams())

  const goToPage = (page: number) => {
    changeFilters({ page })
    window.scrollTo({ top: 0 })
  }

  const hasFilters = filters.q !== '' || filters.city !== '' || filters.voivodeship !== '' || filters.includeInactive

  return (
    <div className="mx-auto max-w-3xl">
      <title>Stations – PowAir</title>
      <header className="mb-5">
        <h1 className="text-[1.75rem] leading-tight font-bold tracking-tight sm:text-4xl">Stations</h1>
        <p className="mt-1 text-muted">GIOŚ air quality monitoring stations across Poland.</p>
      </header>

      <FilterForm filters={filters} onChange={changeFilters} />

      <section aria-labelledby="results-heading" className="mt-6">
        <div className="mb-2 flex min-h-11 items-center justify-between gap-3">
          <h2 id="results-heading" className="text-sm font-semibold text-muted" aria-live="polite">
            {stations.data ? pluralize(stations.data.totalElements, 'station', 'stations') : 'Stations'}
          </h2>
          {hasFilters && (
            <button
              type="button"
              onClick={clearFilters}
              className="-mr-2 min-h-11 rounded-md px-2 text-sm font-semibold text-spruce underline-offset-2 hover:underline"
            >
              Clear filters
            </button>
          )}
        </div>

        {stations.isPending ? (
          <ListSkeleton />
        ) : stations.isError ? (
          <StatePanel
            tone="alert"
            title="Couldn't load stations"
            action={<SecondaryButton onClick={() => stations.refetch()}>Try again</SecondaryButton>}
          >
            The PowAir server didn't respond. Check your connection and try again.
          </StatePanel>
        ) : stations.data.totalElements === 0 ? (
          <StatePanel
            title="No stations match these filters"
            action={hasFilters ? <SecondaryButton onClick={clearFilters}>Clear filters</SecondaryButton> : null}
          >
            {hasFilters
              ? 'Check the spelling, or search by part of the name. Accents are optional: “lodz” finds Łódź.'
              : 'The station list is empty. It fills after the first GIOŚ sync.'}
          </StatePanel>
        ) : (
          <>
            <ul
              aria-busy={stations.isPlaceholderData}
              className={`-mx-4 divide-y divide-rule border-y border-rule bg-paper transition-opacity sm:mx-0 sm:rounded-lg sm:border ${
                stations.isPlaceholderData ? 'opacity-40' : ''
              }`}
            >
              {stations.data.content.map((station) => (
                <StationRow key={station.id} station={station} />
              ))}
            </ul>
            {stations.data.totalPages > 1 && (
              <Pagination
                page={filters.page}
                totalPages={stations.data.totalPages}
                busy={stations.isPlaceholderData}
                onPage={goToPage}
              />
            )}
          </>
        )}
      </section>
    </div>
  )
}

function FilterForm({ filters, onChange }: { filters: StationFilters; onChange: ChangeFilters }) {
  const voivodeships = useVoivodeships()
  const [name, setName] = useDebouncedField(filters.q, (q) => onChange({ q }, true))
  const [city, setCity] = useDebouncedField(filters.city, (value) => onChange({ city: value }, true))

  const submit = (event: FormEvent<HTMLFormElement>) => {
    event.preventDefault()
    onChange({ q: name, city })
    const focused = document.activeElement as HTMLElement | null
    focused?.blur()
  }

  return (
    <form role="search" onSubmit={submit} className="grid gap-4 sm:grid-cols-2">
      <div className="sm:col-span-2">
        <label htmlFor="station-name" className="mb-1.5 block text-sm font-semibold">
          Station name
        </label>
        <input
          id="station-name"
          type="search"
          enterKeyHint="search"
          autoComplete="off"
          spellCheck={false}
          placeholder="e.g. Kossutha"
          value={name}
          onChange={(event) => setName(event.target.value)}
          className={fieldClass}
        />
      </div>

      <div>
        <label htmlFor="station-city" className="mb-1.5 block text-sm font-semibold">
          City
        </label>
        <input
          id="station-city"
          type="search"
          enterKeyHint="search"
          autoComplete="off"
          spellCheck={false}
          placeholder="e.g. Kraków"
          value={city}
          onChange={(event) => setCity(event.target.value)}
          className={fieldClass}
        />
      </div>

      <div>
        <label htmlFor="station-voivodeship" className="mb-1.5 block text-sm font-semibold">
          Voivodeship
        </label>
        <select
          id="station-voivodeship"
          value={filters.voivodeship}
          onChange={(event) => onChange({ voivodeship: event.target.value })}
          className={fieldClass}
        >
          <option value="">All voivodeships</option>
          {voivodeships.data?.map((voivodeship) => (
            <option key={voivodeship} value={voivodeship}>
              {formatVoivodeship(voivodeship)}
            </option>
          ))}
        </select>
      </div>

      <label className="flex min-h-11 items-center gap-3 sm:col-span-2">
        <input
          type="checkbox"
          checked={filters.includeInactive}
          onChange={(event) => onChange({ includeInactive: event.target.checked })}
          className="size-5 accent-spruce"
        />
        <span className="text-base">Show inactive stations</span>
      </label>
    </form>
  )
}

function StationRow({ station }: { station: StationSummary }) {
  const location = useLocation()
  const place = formatPlace(station.city, station.voivodeship)
  return (
    <li>
      <Link
        to={`/stations/${station.id}`}
        state={{ fromSearch: location.search }}
        className="flex min-h-16 items-center gap-3 px-4 py-3 hover:bg-spruce-soft/50 focus-visible:-outline-offset-3"
      >
        <span className="min-w-0 flex-1">
          <span className="block text-[1.0625rem] leading-snug font-semibold text-pretty">{station.name}</span>
          {place && <span className="mt-0.5 block text-sm text-muted">{place}</span>}
        </span>
        {!station.active && <InactiveBadge />}
        <Chevron direction="right" className="text-muted" />
      </Link>
    </li>
  )
}

function ListSkeleton() {
  return (
    <div aria-busy="true" className="-mx-4 border-y border-rule bg-paper sm:mx-0 sm:rounded-lg sm:border">
      <span className="sr-only">Loading stations</span>
      {[1, 2, 3, 4, 5, 6].map((row) => (
        <div key={row} className="border-b border-rule px-4 py-4 last:border-b-0">
          <div className="h-4 w-3/4 rounded bg-rule/70 motion-safe:animate-pulse" />
          <div className="mt-2 h-3 w-2/5 rounded bg-rule/50 motion-safe:animate-pulse" />
        </div>
      ))}
    </div>
  )
}

type PaginationProps = {
  page: number
  totalPages: number
  busy: boolean
  onPage: (page: number) => void
}

function Pagination({ page, totalPages, busy, onPage }: PaginationProps) {
  const buttonClass =
    'inline-flex min-h-11 min-w-11 items-center justify-center gap-1 rounded-md border border-rule bg-paper px-3 text-sm font-semibold text-ink hover:bg-spruce-soft/60 disabled:opacity-40'
  return (
    <nav aria-label="Pagination" className="mt-4 flex items-center justify-between gap-3">
      <button type="button" className={buttonClass} disabled={page === 0 || busy} onClick={() => onPage(page - 1)}>
        <Chevron direction="left" />
        Previous
      </button>
      <p className="text-sm text-muted tabular-nums">
        Page {page + 1} of {totalPages}
      </p>
      <button
        type="button"
        className={buttonClass}
        disabled={page >= totalPages - 1 || busy}
        onClick={() => onPage(page + 1)}
      >
        Next
        <Chevron direction="right" />
      </button>
    </nav>
  )
}
