import type { FormEvent } from 'react'
import { Link, useLocation, useSearchParams } from 'react-router'
import { PAGE_SIZE, useStations, useVoivodeships } from '../api/stations.ts'
import type { StationFilters, StationSummary } from '../api/stations.ts'
import { isClientError } from '../api/http.ts'
import { SecondaryButton, StatePanel } from '../components/StatePanel.tsx'
import { InactiveBadge } from '../components/StatusBadge.tsx'
import { formatPlace, formatVoivodeship, pluralize } from '../lib/format.ts'
import { useDebouncedField } from '../lib/useDebouncedField.ts'

const MAX_PAGE_INDEX = Math.floor(2_147_483_647 / PAGE_SIZE) - 1

function readFilters(params: URLSearchParams): StationFilters {
  const page = Number.parseInt(params.get('page') ?? '', 10)
  return {
    q: params.get('q')?.trim() ?? '',
    city: params.get('city')?.trim() ?? '',
    voivodeship: params.get('voivodeship') ?? '',
    includeInactive: params.get('inactive') === '1',
    page: Number.isInteger(page) && page > 1 ? Math.min(page - 1, MAX_PAGE_INDEX) : 0,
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

export function StationsPage() {
  const [searchParams, setSearchParams] = useSearchParams()
  const filters = readFilters(searchParams)
  const stations = useStations(filters)

  const update = (changes: Partial<StationFilters>, replace = false) => {
    setSearchParams((current) => writeFilters({ ...readFilters(current), page: 0, ...changes }), { replace })
  }

  const hasFilters = Boolean(filters.q || filters.city || filters.voivodeship || filters.includeInactive)

  const goToPage = (page: number) => {
    update({ page })
    window.scrollTo({ top: 0 })
  }

  return (
    <div className="mx-auto max-w-3xl">
      <title>Stations – PowAir</title>
      <header className="mb-5">
        <h1 className="text-[1.75rem] leading-tight font-bold tracking-tight sm:text-4xl">Stations</h1>
        <p className="mt-1 text-muted">GIOŚ air quality monitoring stations across Poland.</p>
      </header>

      <FilterForm filters={filters} onChange={update} />

      <section aria-labelledby="results-heading" className="mt-6">
        <div className="mb-2 flex min-h-11 items-center justify-between gap-3">
          <h2 id="results-heading" className="text-sm font-semibold text-muted" aria-live="polite">
            {stations.data ? pluralize(stations.data.totalElements, 'station', 'stations') : 'Stations'}
          </h2>
          {hasFilters && stations.data?.totalElements !== 0 && (
            <button
              type="button"
              onClick={() => setSearchParams(new URLSearchParams())}
              className="-mr-2 min-h-11 rounded-md px-2 text-sm font-semibold text-spruce underline-offset-2 hover:underline"
            >
              Clear filters
            </button>
          )}
        </div>

        <Results
          query={stations}
          hasFilters={hasFilters}
          onClear={() => setSearchParams(new URLSearchParams())}
          onFirstPage={() => goToPage(0)}
        />

        {stations.data && stations.data.totalPages > 1 && (
          <Pagination
            page={filters.page}
            totalPages={stations.data.totalPages}
            busy={stations.isPlaceholderData}
            onPage={goToPage}
          />
        )}
      </section>
    </div>
  )
}

function FilterForm({
  filters,
  onChange,
}: {
  filters: StationFilters
  onChange: (changes: Partial<StationFilters>, replace?: boolean) => void
}) {
  const voivodeships = useVoivodeships()
  const name = useDebouncedField(filters.q, (q) => onChange({ q }, true))
  const city = useDebouncedField(filters.city, (value) => onChange({ city: value }, true))

  const options = voivodeships.data ?? []
  const wanted = filters.voivodeship.toLocaleLowerCase('pl')
  const selectedVoivodeship = options.find((v) => v.toLocaleLowerCase('pl') === wanted) ?? filters.voivodeship
  const knownVoivodeship = selectedVoivodeship !== filters.voivodeship || options.includes(filters.voivodeship)

  const submit = (event: FormEvent<HTMLFormElement>) => {
    event.preventDefault()
    name.flush()
    city.flush()
    if (document.activeElement instanceof HTMLElement) document.activeElement.blur()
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
          value={name.draft}
          onChange={(event) => name.setDraft(event.target.value)}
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
          value={city.draft}
          onChange={(event) => city.setDraft(event.target.value)}
          className={fieldClass}
        />
      </div>

      <div>
        <label htmlFor="station-voivodeship" className="mb-1.5 block text-sm font-semibold">
          Voivodeship
        </label>
        <div className="relative">
          <select
            id="station-voivodeship"
            value={selectedVoivodeship}
            onChange={(event) => onChange({ voivodeship: event.target.value })}
            className={`${fieldClass} appearance-none pr-10`}
          >
            <option value="">All voivodeships</option>
            {filters.voivodeship && !knownVoivodeship && (
              <option value={filters.voivodeship}>{formatVoivodeship(filters.voivodeship)}</option>
            )}
            {options.map((voivodeship) => (
              <option key={voivodeship} value={voivodeship}>
                {formatVoivodeship(voivodeship)}
              </option>
            ))}
          </select>
          <svg
            aria-hidden="true"
            viewBox="0 0 20 20"
            className="pointer-events-none absolute top-1/2 right-3 size-5 -translate-y-1/2 fill-muted"
          >
            <path d="M5.3 7.3a1 1 0 0 1 1.4 0L10 10.6l3.3-3.3a1 1 0 1 1 1.4 1.4l-4 4a1 1 0 0 1-1.4 0l-4-4a1 1 0 0 1 0-1.4z" />
          </svg>
        </div>
      </div>

      <label className="flex min-h-11 cursor-pointer items-center gap-3 sm:col-span-2">
        <input
          type="checkbox"
          checked={filters.includeInactive}
          onChange={(event) => onChange({ includeInactive: event.target.checked })}
          className="peer sr-only"
        />
        <span
          aria-hidden="true"
          className="relative h-7 w-12 shrink-0 rounded-full bg-rule transition-colors peer-checked:bg-spruce peer-focus-visible:outline-3 peer-focus-visible:outline-offset-2 peer-focus-visible:outline-spruce after:absolute after:top-1 after:left-1 after:size-5 after:rounded-full after:bg-paper after:shadow-sm after:transition-transform peer-checked:after:translate-x-5 motion-reduce:transition-none motion-reduce:after:transition-none"
        />
        <span className="text-base">Show inactive stations</span>
      </label>
    </form>
  )
}

function Results({
  query,
  hasFilters,
  onClear,
  onFirstPage,
}: {
  query: ReturnType<typeof useStations>
  hasFilters: boolean
  onClear: () => void
  onFirstPage: () => void
}) {
  if (query.isPending) return <ListSkeleton />

  if (query.isError && !query.data && isClientError(query.error)) {
    return (
      <StatePanel
        title="This link has filters the list can't use"
        action={<SecondaryButton onClick={onClear}>Show all stations</SecondaryButton>}
      >
        Part of the address was changed or cut off. Start again from the full station list.
      </StatePanel>
    )
  }

  if (query.isError && !query.data) {
    return (
      <StatePanel
        tone="alert"
        title="Couldn't load stations"
        action={<SecondaryButton onClick={() => void query.refetch()}>Try again</SecondaryButton>}
      >
        The PowAir server didn't respond. Check your connection and try again.
      </StatePanel>
    )
  }

  const page = query.data
  if (!page) return null

  if (page.totalElements === 0) {
    return (
      <StatePanel
        title="No stations match these filters"
        action={hasFilters ? <SecondaryButton onClick={onClear}>Clear filters</SecondaryButton> : undefined}
      >
        {hasFilters
          ? 'Check the spelling, or search by part of the name. Accents are optional: “lodz” finds Łódź.'
          : 'The station list is empty. It fills after the first GIOŚ sync.'}
      </StatePanel>
    )
  }

  if (page.content.length === 0) {
    return (
      <StatePanel
        title="This page is past the end of the list"
        action={<SecondaryButton onClick={onFirstPage}>Go to the first page</SecondaryButton>}
      />
    )
  }

  return (
    <ul
      key={query.dataUpdatedAt}
      aria-busy={query.isPlaceholderData}
      className={`-mx-4 divide-y divide-rule border-y border-rule bg-paper motion-safe:animate-[list-in_220ms_ease-out] sm:mx-0 sm:rounded-lg sm:border ${
        query.isPlaceholderData ? 'opacity-40 transition-opacity' : ''
      }`}
    >
      {page.content.map((station) => (
        <StationRow key={station.id} station={station} />
      ))}
    </ul>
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
        <svg aria-hidden="true" viewBox="0 0 20 20" className="size-5 shrink-0 fill-muted">
          <path d="M7.3 14.7a1 1 0 0 1 0-1.4l3.3-3.3-3.3-3.3a1 1 0 0 1 1.4-1.4l4 4a1 1 0 0 1 0 1.4l-4 4a1 1 0 0 1-1.4 0z" />
        </svg>
      </Link>
    </li>
  )
}

function ListSkeleton() {
  return (
    <div aria-busy="true" className="-mx-4 border-y border-rule bg-paper sm:mx-0 sm:rounded-lg sm:border">
      <span className="sr-only">Loading stations</span>
      {Array.from({ length: 6 }, (_, index) => (
        <div key={index} className="border-b border-rule px-4 py-4 last:border-b-0">
          <div className="h-4 w-3/4 rounded bg-rule/70 motion-safe:animate-pulse" />
          <div className="mt-2 h-3 w-2/5 rounded bg-rule/50 motion-safe:animate-pulse" />
        </div>
      ))}
    </div>
  )
}

function Pagination({
  page,
  totalPages,
  busy,
  onPage,
}: {
  page: number
  totalPages: number
  busy: boolean
  onPage: (page: number) => void
}) {
  const buttonClass =
    'inline-flex min-h-11 min-w-11 items-center justify-center gap-1 rounded-md border border-rule bg-paper px-3 text-sm font-semibold text-ink hover:bg-spruce-soft/60 disabled:cursor-not-allowed disabled:opacity-40 disabled:hover:bg-paper'
  return (
    <nav aria-label="Pagination" className="mt-4 flex items-center justify-between gap-3">
      <button type="button" className={buttonClass} disabled={page === 0 || busy} onClick={() => onPage(page - 1)}>
        <svg aria-hidden="true" viewBox="0 0 20 20" className="size-5 fill-current">
          <path d="M12.7 5.3a1 1 0 0 1 0 1.4L9.4 10l3.3 3.3a1 1 0 0 1-1.4 1.4l-4-4a1 1 0 0 1 0-1.4l4-4a1 1 0 0 1 1.4 0z" />
        </svg>
        Previous
      </button>
      <p className="text-sm text-muted tabular-nums">
        Page {Math.min(page + 1, totalPages)} of {totalPages}
      </p>
      <button
        type="button"
        className={buttonClass}
        disabled={page >= totalPages - 1 || busy}
        onClick={() => onPage(page + 1)}
      >
        Next
        <svg aria-hidden="true" viewBox="0 0 20 20" className="size-5 fill-current">
          <path d="M7.3 14.7a1 1 0 0 1 0-1.4l3.3-3.3-3.3-3.3a1 1 0 0 1 1.4-1.4l4 4a1 1 0 0 1 0 1.4l-4 4a1 1 0 0 1-1.4 0z" />
        </svg>
      </button>
    </nav>
  )
}

