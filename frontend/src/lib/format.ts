export function formatVoivodeship(voivodeship: string): string {
  return voivodeship.toLocaleLowerCase('pl')
}

export function formatPlace(city: string | null, voivodeship: string | null): string {
  const parts = [city, voivodeship ? `woj. ${formatVoivodeship(voivodeship)}` : null]
  return parts.filter(Boolean).join(', ')
}

const coordinateFormat = new Intl.NumberFormat('en', {
  minimumFractionDigits: 6,
  maximumFractionDigits: 6,
})

export function formatLatitude(value: number): string {
  return `${coordinateFormat.format(Math.abs(value))}° ${value < 0 ? 'S' : 'N'}`
}

export function formatLongitude(value: number): string {
  return `${coordinateFormat.format(Math.abs(value))}° ${value < 0 ? 'W' : 'E'}`
}

export function pluralize(count: number, singular: string, plural: string): string {
  return `${count.toLocaleString('en')} ${count === 1 ? singular : plural}`
}

const valueFormat = new Intl.NumberFormat('en', { maximumFractionDigits: 3, useGrouping: false })

export function formatValue(value: number): string {
  return valueFormat.format(value)
}

const timeFormat = new Intl.DateTimeFormat('en-GB', { hour: '2-digit', minute: '2-digit' })
const dateFormat = new Intl.DateTimeFormat('en-GB', { day: 'numeric', month: 'short', year: 'numeric' })

export function formatReadingTime(at: Date, now: Date): string {
  const time = timeFormat.format(at)
  if (at.toDateString() === now.toDateString()) return time
  return `${dateFormat.format(at)}, ${time}`
}

const MINUTE_MS = 60 * 1000
const HOUR_MS = 60 * MINUTE_MS
const DAY_MS = 24 * HOUR_MS

export function formatAge(ageMs: number): string {
  if (ageMs < MINUTE_MS) return 'just now'
  if (ageMs < HOUR_MS) return `${Math.floor(ageMs / MINUTE_MS)} min ago`
  if (ageMs < DAY_MS) return `${Math.floor(ageMs / HOUR_MS)} h ago`
  const days = Math.floor(ageMs / DAY_MS)
  return days === 1 ? '1 day ago' : `${days} days ago`
}
