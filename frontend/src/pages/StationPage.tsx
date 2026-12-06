import type { ReactNode } from 'react'
import { Link, useLocation, useParams } from 'react-router'
import { useStation } from '../api/stations.ts'
import type { StationDetails } from '../api/stations.ts'
import { ApiError } from '../api/http.ts'
import { Chevron } from '../components/Chevron.tsx'
import { CurrentAirQualitySection } from '../components/CurrentAirQuality.tsx'
import { SecondaryButton, StatePanel } from '../components/StatePanel.tsx'
import { InactiveBadge } from '../components/StatusBadge.tsx'
import { formatLatitude, formatLongitude, formatVoivodeship } from '../lib/format.ts'

export function StationPage() {
  const params = useParams()
  const id = params.id && /^\d+$/.test(params.id) ? Number(params.id) : null
  const station = useStation(id)
  const notFound = id === null || (station.error instanceof ApiError && station.error.status < 500)

  return (
    <div className="mx-auto max-w-3xl">
      <BackLink />
      {notFound ? (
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
          action={<SecondaryButton onClick={() => station.refetch()}>Try again</SecondaryButton>}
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
  const fromSearch: string = location.state?.fromSearch ?? ''
  return (
    <Link
      to={`/stations${fromSearch}`}
      className="-ml-2 mb-3 inline-flex min-h-11 items-center gap-1 rounded-md px-2 text-sm font-semibold text-spruce hover:bg-spruce-soft/60"
    >
      <Chevron direction="left" />
      {fromSearch ? 'Back to results' : 'All stations'}
    </Link>
  )
}

function Details({ station }: { station: StationDetails }) {
  const addressLines: string[] = []
  if (station.street) addressLines.push(station.street)
  if (station.city) addressLines.push(station.city)
  if (station.voivodeship) addressLines.push(`woj. ${formatVoivodeship(station.voivodeship)}`)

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

      <CurrentAirQualitySection stationId={station.id} hasPollutants={station.pollutants.length > 0} />

      <section aria-labelledby="details-heading">
        <h2 id="details-heading" className="mb-3 text-lg font-bold">
          Station details
        </h2>
        <dl className="-mx-4 divide-y divide-rule border-y border-rule bg-paper sm:mx-0 sm:rounded-lg sm:border">
          <DetailRow term="Address">
            {addressLines.length > 0 ? (
              addressLines.map((line) => (
                <span key={line} className="block">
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
        {[1, 2, 3].map((row) => (
          <div key={row} className="flex gap-4 border-b border-rule px-4 py-4 last:border-b-0">
            <div className="h-6 w-14 rounded bg-rule/70 motion-safe:animate-pulse" />
            <div className="h-4 flex-1 rounded bg-rule/50 motion-safe:animate-pulse" />
          </div>
        ))}
      </div>
    </div>
  )
}
