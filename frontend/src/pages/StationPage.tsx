import type { ReactNode } from 'react'
import { Link, useLocation, useParams } from 'react-router'
import { useStation } from '../api/stations.ts'
import type { Pollutant, StationDetails } from '../api/stations.ts'
import { ApiError } from '../api/http.ts'
import { Formula, Unit } from '../components/Chemistry.tsx'
import { SecondaryButton, StatePanel } from '../components/StatePanel.tsx'
import { InactiveBadge } from '../components/StatusBadge.tsx'
import { formatLatitude, formatLongitude, formatVoivodeship } from '../lib/format.ts'

function parseId(value: string | undefined): number | null {
  if (!value || !/^\d+$/.test(value)) return null
  const id = Number(value)
  return Number.isSafeInteger(id) && id > 0 && id <= 2_147_483_647 ? id : null
}

export function StationPage() {
  const params = useParams()
  const id = parseId(params.id)
  const station = useStation(id)

  return (
    <div className="mx-auto max-w-3xl">
      <BackLink />
      {id === null || (station.error instanceof ApiError && [400, 404].includes(station.error.status)) ? (
        <>
          <title>Station not found – PowAir</title>
          <StatePanel title="Station not found">
            There is no station at this address. It may have been removed from GIOŚ, or the link is incomplete.
          </StatePanel>
        </>
      ) : station.isPending ? (
        <DetailsSkeleton />
      ) : station.isError ? (
        <StatePanel
          tone="alert"
          title="Couldn't load this station"
          action={<SecondaryButton onClick={() => void station.refetch()}>Try again</SecondaryButton>}
        >
          The PowAir server didn't respond. Check your connection and try again.
        </StatePanel>
      ) : (
        <Details station={station.data} />
      )}
    </div>
  )
}

function BackLink() {
  const location = useLocation()
  const state = location.state as { fromSearch?: unknown } | null
  const fromSearch = typeof state?.fromSearch === 'string' ? state.fromSearch : ''
  return (
    <Link
      to={`/stations${fromSearch}`}
      className="-ml-2 mb-3 inline-flex min-h-11 items-center gap-1 rounded-md px-2 text-sm font-semibold text-spruce hover:bg-spruce-soft/60"
    >
      <svg aria-hidden="true" viewBox="0 0 20 20" className="size-5 fill-current">
        <path d="M12.7 5.3a1 1 0 0 1 0 1.4L9.4 10l3.3 3.3a1 1 0 0 1-1.4 1.4l-4-4a1 1 0 0 1 0-1.4l4-4a1 1 0 0 1 1.4 0z" />
      </svg>
      {fromSearch ? 'Back to results' : 'All stations'}
    </Link>
  )
}

function Details({ station }: { station: StationDetails }) {
  const addressLines = [
    station.street,
    station.city,
    station.voivodeship ? `woj. ${formatVoivodeship(station.voivodeship)}` : null,
  ].filter((line): line is string => Boolean(line))

  return (
    <article>
      <title>{`${station.name} – PowAir`}</title>
      <header className="mb-7">
        {!station.active && (
          <div className="mb-3 flex flex-wrap items-center gap-x-3 gap-y-1">
            <InactiveBadge />
            <p className="text-sm text-muted">This station no longer sends measurements to GIOŚ.</p>
          </div>
        )}
        <h1 className="text-[1.75rem] leading-tight font-bold tracking-tight text-balance sm:text-4xl">
          {station.name}
        </h1>
      </header>

      <section aria-labelledby="pollutants-heading" className="mb-8">
        <h2 id="pollutants-heading" className="mb-3 text-lg font-bold">
          What it measures
        </h2>
        {station.pollutants.length === 0 ? (
          <StatePanel title="No measured pollutants listed">
            GIOŚ hasn't published sensors for this station yet. They appear after the next metadata sync.
          </StatePanel>
        ) : (
          <ul className="-mx-4 grid border-y border-rule bg-paper sm:mx-0 sm:grid-cols-2 sm:rounded-lg sm:border">
            {station.pollutants.map((pollutant) => (
              <PollutantItem key={pollutant.code} pollutant={pollutant} />
            ))}
          </ul>
        )}
      </section>

      <section aria-labelledby="details-heading">
        <h2 id="details-heading" className="mb-3 text-lg font-bold">
          Station details
        </h2>
        <dl className="-mx-4 divide-y divide-rule border-y border-rule bg-paper sm:mx-0 sm:rounded-lg sm:border">
          <DetailRow term="Address">
            {addressLines.length > 0 ? (
              addressLines.map((line, index) => (
                <span key={index} className="block">
                  {line}
                </span>
              ))
            ) : (
              <span className="text-muted">Not provided by GIOŚ</span>
            )}
          </DetailRow>
          <DetailRow term="Coordinates">
            {station.latitude !== null && station.longitude !== null ? (
              <span className="tabular-nums">
                <span className="block">{formatLatitude(station.latitude)}</span>
                <span className="block">{formatLongitude(station.longitude)}</span>
              </span>
            ) : (
              <span className="text-muted">Not provided by GIOŚ</span>
            )}
          </DetailRow>
          {station.code && <DetailRow term="GIOŚ station code">{station.code}</DetailRow>}
        </dl>
      </section>
    </article>
  )
}

function PollutantItem({ pollutant }: { pollutant: Pollutant }) {
  return (
    <li className="flex items-baseline gap-4 border-b border-rule px-4 py-3.5 last:border-b-0 sm:[&:nth-last-child(2):nth-child(odd)]:border-b-0 sm:odd:border-r">
      <span className="w-[4.5rem] shrink-0 text-2xl leading-none font-bold text-spruce">
        <Formula code={pollutant.code} />
      </span>
      <span className="min-w-0">
        <span className="block leading-snug">{pollutant.name}</span>
        <span className="block text-sm text-muted">
          measured in <Unit unit={pollutant.unit} />
        </span>
      </span>
    </li>
  )
}

function DetailRow({ term, children }: { term: string; children: ReactNode }) {
  return (
    <div className="grid gap-1 px-4 py-3.5 sm:grid-cols-[11rem_1fr] sm:gap-4">
      <dt className="text-sm font-semibold text-muted">{term}</dt>
      <dd className="break-words">{children}</dd>
    </div>
  )
}

function DetailsSkeleton() {
  return (
    <div aria-busy="true">
      <span className="sr-only">Loading station</span>
      <div className="h-8 w-4/5 rounded bg-rule/70 motion-safe:animate-pulse" />
      <div className="mt-9 h-5 w-40 rounded bg-rule/60 motion-safe:animate-pulse" />
      <div className="-mx-4 mt-3 border-y border-rule bg-paper sm:mx-0 sm:rounded-lg sm:border">
        {Array.from({ length: 3 }, (_, index) => (
          <div key={index} className="flex gap-4 border-b border-rule px-4 py-4 last:border-b-0">
            <div className="h-6 w-14 rounded bg-rule/70 motion-safe:animate-pulse" />
            <div className="h-4 flex-1 rounded bg-rule/50 motion-safe:animate-pulse" />
          </div>
        ))}
      </div>
    </div>
  )
}
