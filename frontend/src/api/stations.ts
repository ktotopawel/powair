import { keepPreviousData, useQuery } from '@tanstack/react-query'
import { getJson } from './http.ts'

export type StationSummary = {
  id: number
  code: string | null
  name: string
  city: string | null
  voivodeship: string | null
  street: string | null
  active: boolean
}

export type Pollutant = {
  code: string
  name: string
  unit: string
}

export type StationDetails = StationSummary & {
  latitude: number | null
  longitude: number | null
  pollutants: Pollutant[]
}

export type CurrentValue = Pollutant & {
  value: number | null
  measuredAt: string | null
  averaging: '1g' | '24g' | null
  source: 'live_api' | 'archive' | null
}

export type CurrentAirQuality = {
  stationId: number
  pollutants: CurrentValue[]
}

export type PageResponse<T> = {
  content: T[]
  page: number
  size: number
  totalElements: number
  totalPages: number
}

export type StationFilters = {
  q: string
  city: string
  voivodeship: string
  includeInactive: boolean
  page: number
}

export const PAGE_SIZE = 20

function stationsUrl(filters: StationFilters): string {
  const params = new URLSearchParams({ page: String(filters.page), size: String(PAGE_SIZE) })
  if (filters.q) params.set('q', filters.q)
  if (filters.city) params.set('city', filters.city)
  if (filters.voivodeship) params.set('voivodeship', filters.voivodeship)
  if (filters.includeInactive) params.set('includeInactive', 'true')
  return `/api/stations?${params}`
}

export function useStations(filters: StationFilters) {
  return useQuery({
    queryKey: ['stations', filters],
    queryFn: ({ signal }) => getJson<PageResponse<StationSummary>>(stationsUrl(filters), signal),
    placeholderData: keepPreviousData,
    staleTime: 30_000,
  })
}

export function useStation(id: number | null) {
  return useQuery({
    queryKey: ['station', id],
    queryFn: ({ signal }) => getJson<StationDetails>(`/api/stations/${id}`, signal),
    enabled: id !== null,
  })
}

export function useCurrentAirQuality(id: number) {
  return useQuery({
    queryKey: ['station', id, 'current'],
    queryFn: ({ signal }) => getJson<CurrentAirQuality>(`/api/stations/${id}/current`, signal),
    refetchInterval: 5 * 60 * 1000,
    refetchOnWindowFocus: true,
  })
}

export function useVoivodeships() {
  return useQuery({
    queryKey: ['voivodeships'],
    queryFn: ({ signal }) => getJson<string[]>('/api/stations/voivodeships', signal),
    staleTime: 60 * 60 * 1000,
  })
}
