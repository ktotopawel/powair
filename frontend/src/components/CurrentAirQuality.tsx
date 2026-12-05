import { useCurrentAirQuality } from '../api/stations.ts'
import type { CurrentValue } from '../api/stations.ts'
import { formatAge, formatReadingTime, formatValue } from '../lib/format.ts'
import { useNow } from '../lib/useNow.ts'
import { Formula, Unit } from './Chemistry.tsx'
import { SecondaryButton, StatePanel } from './StatePanel.tsx'
import { StaleBadge } from './StatusBadge.tsx'

const STALE_AFTER_MS = 6 * 60 * 60 * 1000

function sourceLabel(source: CurrentValue['source']): string {
  return source === 'archive' ? 'GIOŚ, verified data' : 'GIOŚ, unverified data'
}

function averagingLabel(averaging: CurrentValue['averaging']): string | null {
  if (averaging === '1g') return '1 h average'
  if (averaging === '24g') return '24 h average'
  return null
}

type Props = {
  stationId: number
  hasPollutants: boolean
}

export function CurrentAirQualitySection({ stationId, hasPollutants }: Props) {
  const current = useCurrentAirQuality(stationId)

  let content
  if (!hasPollutants) {
    content = (
      <StatePanel title="No measured pollutants listed">
        GIOŚ hasn't published sensors for this station yet. They appear after the next metadata sync.
      </StatePanel>
    )
  } else if (current.isPending) {
    content = <CurrentSkeleton />
  } else if (current.isError) {
    content = (
      <StatePanel
        tone="alert"
        title="Couldn't load current values"
        action={<SecondaryButton onClick={() => current.refetch()}>Try again</SecondaryButton>}
      >
        The PowAir server didn't respond. Check your connection and try again.
      </StatePanel>
    )
  } else {
    content = <CurrentValues pollutants={current.data.pollutants} refreshing={current.isRefetching} />
  }

  return (
    <section aria-labelledby="current-heading" className="mb-8">
      <h2 id="current-heading" className="mb-3 text-lg font-bold">
        Current air quality
      </h2>
      {content}
    </section>
  )
}

function CurrentValues({ pollutants, refreshing }: { pollutants: CurrentValue[]; refreshing: boolean }) {
  const now = useNow()
  const withData = pollutants.filter((pollutant) => pollutant.value !== null)
  const withoutData = pollutants.filter((pollutant) => pollutant.value === null)

  return (
    <ul
      aria-busy={refreshing}
      className={`-mx-4 border-y border-rule bg-paper transition-opacity sm:mx-0 sm:rounded-lg sm:border ${
        refreshing ? 'opacity-40' : ''
      }`}
    >
      {withData.map((pollutant) => (
        <ValueRow key={pollutant.code} pollutant={pollutant} now={now} />
      ))}
      {withoutData.map((pollutant) => (
        <NoDataRow key={pollutant.code} pollutant={pollutant} />
      ))}
    </ul>
  )
}

function PollutantName({ pollutant }: { pollutant: CurrentValue }) {
  return (
    <span className="flex min-w-0 items-baseline gap-3">
      <span className="min-w-[4.5rem] shrink-0 text-xl leading-none font-bold whitespace-nowrap text-spruce">
        <Formula code={pollutant.code} />
      </span>
      <span className="min-w-0 leading-snug break-words">{pollutant.name}</span>
    </span>
  )
}

function ValueRow({ pollutant, now }: { pollutant: CurrentValue; now: Date }) {
  const measuredAt = new Date(pollutant.measuredAt!)
  const ageMs = Math.max(0, now.getTime() - measuredAt.getTime())
  const stale = ageMs > STALE_AFTER_MS
  const averaging = averagingLabel(pollutant.averaging)

  return (
    <li className="grid gap-2 border-b border-rule px-4 py-3.5 last:border-b-0 sm:grid-cols-[1fr_auto] sm:gap-6">
      <PollutantName pollutant={pollutant} />
      <div className="pl-[5.25rem] sm:pl-0 sm:text-right">
        <p className={`text-xl leading-tight font-bold tabular-nums ${stale ? 'text-muted' : 'text-ink'}`}>
          {formatValue(pollutant.value!)}{' '}
          <span className="text-base font-semibold">
            <Unit unit={pollutant.unit} />
          </span>
        </p>
        <p className="mt-1 flex flex-wrap items-center gap-x-2 gap-y-1 text-sm text-muted sm:justify-end">
          {stale && <StaleBadge />}
          <time dateTime={pollutant.measuredAt!} className="tabular-nums">
            {formatReadingTime(measuredAt, now)}
          </time>
          <span aria-hidden="true">·</span>
          <span className={stale ? 'font-semibold text-ochre' : ''}>{formatAge(ageMs)}</span>
        </p>
        <p className="mt-0.5 text-sm text-muted">
          {averaging && `${averaging} · `}
          {sourceLabel(pollutant.source)}
        </p>
      </div>
    </li>
  )
}

function NoDataRow({ pollutant }: { pollutant: CurrentValue }) {
  return (
    <li className="grid gap-2 border-b border-rule px-4 py-3.5 last:border-b-0 sm:grid-cols-[1fr_auto] sm:gap-6">
      <PollutantName pollutant={pollutant} />
      <p className="pl-[5.25rem] text-sm font-semibold text-muted sm:pl-0 sm:text-right">No data</p>
    </li>
  )
}

function CurrentSkeleton() {
  return (
    <div aria-busy="true" className="-mx-4 border-y border-rule bg-paper sm:mx-0 sm:rounded-lg sm:border">
      <span className="sr-only">Loading current values</span>
      {[1, 2, 3, 4].map((row) => (
        <div key={row} className="grid gap-2 border-b border-rule px-4 py-4 last:border-b-0">
          <div className="flex gap-3">
            <div className="h-5 w-14 rounded bg-rule/70 motion-safe:animate-pulse" />
            <div className="h-4 flex-1 rounded bg-rule/50 motion-safe:animate-pulse" />
          </div>
          <div className="ml-[5.25rem] h-5 w-28 rounded bg-rule/60 motion-safe:animate-pulse" />
        </div>
      ))}
    </div>
  )
}
