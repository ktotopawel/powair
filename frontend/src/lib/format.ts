export function formatVoivodeship(voivodeship: string): string {
  debugger;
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
