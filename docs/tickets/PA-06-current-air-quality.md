# PA-06: Current air quality at a station (F2)

| | |
|---|---|
| Feature | F2 Current air quality at a station |
| Branch | `feature/current-air-quality` |
| Owner | Paweł (backend), Claude (frontend, review, help) |
| Size | M: about 2 working sessions |
| Depends on | PA-05 (live measurements are in the database), PA-03 (station page) |

## Why

PA-05 fills `measurements` every hour, but nobody can see them. This ticket puts the latest value of every pollutant on the station page: value, unit, time, how old it is, and where it comes from. Missing data is shown as missing, and old data is visibly marked, so the page never looks fresher or more complete than it is.

## Scope

### Backend

1. **`GET /api/stations/{id}/current`**: the latest value per pollutant of the station.
   ```json
   { "stationId": 128,
     "pollutants": [
       { "code": "PM10", "name": "pył zawieszony PM10", "unit": "µg/m3",
         "value": 76.9, "measuredAt": "2026-12-05T14:00:00Z", "averaging": "1g", "source": "live_api" },
       { "code": "BaP(PM10)", "name": "benzo(a)piren w PM10", "unit": "ng/m3",
         "value": null, "measuredAt": null, "averaging": null, "source": null }
     ] }
   ```
   - **One entry per pollutant (decided).** The same pollutants as `GET /api/stations/{id}`, sorted by code.
   - The entry carries the newest measurement among all of that pollutant's sensors at this station. If two sensors have a value for the same hour, prefer `1g` over `24g`.
   - A pollutant with no measurement at all has `value`, `measuredAt`, `averaging` and `source` set to `null`. It never gets `0`.
   - `measuredAt` is an ISO-8601 instant in UTC: the stored label, the end of the averaging period.
   - `source` is the `source_type` of the measurement's data source (`live_api` or `archive`), so the UI can say "unverified" or "verified".
   - **No `stale` flag and no age (decided).** The frontend computes both from `measuredAt`, so they keep ticking while the page is open.
   - Unknown station: `404` `ProblemDetail`; non-numeric id: `400`, as in PA-03.
   - Works for inactive stations: they show their last values, which the UI marks as old.
2. **DTOs** are records (`CurrentAirQuality`, `CurrentValue` or similar). No entity leaves the service.
3. **Security.** Public. `GET /api/stations/**` is already open in `SecurityConfig`; add a test for the new path.
4. **OpenAPI and Bruno.** The endpoint shows in Swagger UI. Add `bruno/PowAir/station-current.bru` (Katowice Kossutha) and `station-current-not-found.bru`.

### Frontend (Claude)

5. **"Current air quality" section** at the top of the station page, above "Station details".
   - It replaces the "What it measures" list. Both would list the same pollutants, so the station page shows one list. The API keeps `pollutants` in station details (F1 acceptance).
   - Fetched separately from the station details. If current values fail, the rest of the page still shows.
6. **One row per pollutant:**
   - formula (existing `Formula` component) and Polish name;
   - value with unit, trailing zeros dropped (`76.900` → `76.9`);
   - time of the reading in local time (`16:00`, with the date when it's not today);
   - age as text (`3 h ago`, `25 min ago`, `2 days ago`);
   - `1 h` / `24 h` averaging when known;
   - a real `0` is shown as `0`.
7. **No data:** a row with no measurement says "No data". There's no value, no 0 and no dash that could read as a number. Rows with values come first, then the "No data" rows, each group sorted by code.
8. **Stale data:** a value older than 6 h is visibly marked: a "stale" badge, the value muted, the age emphasised. Not by colour alone. The 6 h rule lives in one constant.
9. **Source label:** "GIOŚ, unverified data" for live values, "GIOŚ, verified data" for archive values, in every row that has a value (decision 8).
10. **Refresh:**
    - values refetch every 5 minutes and when the tab regains focus;
    - ages re-render every minute without a request;
    - a refetch shows a conventional visible cue, the same as the station list, never a text note.
11. **States:**
    - loading: a skeleton of a few rows;
    - error: a panel with "Try again", in this section only;
    - a station with no pollutants keeps PA-03's message.
12. **Mobile-first:** designed for 375 px. Rows stack value and age under the name. No horizontal scroll, and the touch targets the page adds are at least 44 px.

## Out of scope (separate tickets)

- History, charts, date ranges (F3).
- Air-quality colours, levels or an index: computing our own AQI is out of scope in the DoD. Values are shown as numbers with units, without judging them.
- Current values in the station list.
- Alerts (F5, F6).
- Showing every sensor separately (decided: one row per pollutant).

## Acceptance criteria

- [x] `GET /api/stations/{id}/current` for Katowice Kossutha returns 18 pollutant entries. Those with live data (PM10, PM2.5, NO, NO2, NOx, O3, SO2…) have a value from the last import; the manual-only ones (BaP, As, Cd…) have `null` values.
- [x] PM10 at Kossutha has two sensors (hourly and manual); the entry shows the hourly value with `averaging: "1g"`.
- [x] No entry has `value: 0` unless GIOŚ sent 0 for that hour.
- [x] `measuredAt` is UTC: GIOŚ `15:00` CET is `14:00:00Z`.
- [x] Unknown id returns `404`, `abc` returns `400`, both as `ProblemDetail`; the endpoint works without logging in.
- [x] Swagger UI lists the endpoint; Bruno requests exist.
- [x] The station page shows the values with unit, local time and age, and the source label.
- [x] Pollutants without data say "No data", grouped after those with values.
- [x] A value older than 6 h is marked stale. To check: stop the live import, or open an inactive station.
- [x] Ages update while the page stays open; values refetch after 5 minutes and on tab focus.
- [x] Loading and error states work for the section on its own (error check: stop the backend after the page has loaded, then refocus the tab).
- [x] On a 375 px screen: no horizontal scroll, touch targets at least 44 px.
- [x] Tests:
  - [x] repository/query test on Testcontainers Postgres: newest value per pollutant, two sensors for one pollutant (newest wins, `1g` wins a tie), a pollutant with no data, a real 0, an inactive station;
  - [x] controller test (`@WebMvcTest`): response shape with nulls, `404` and `400` as `ProblemDetail`;
  - [x] security test: the endpoint is public.
- [x] `./mvnw test`, `npm run build` and `npm run lint` pass (CI green once PA-04 is in).

## Decisions (agreed 2026-12-05)

1. **Separate endpoint** `GET /api/stations/{id}/current`, not a field in station details: details can be cached for long, current values refresh on their own.
2. **Age and stale are computed in the frontend** from `measuredAt`; the API returns no `stale` flag.
3. **One entry per pollutant**, newest value among its sensors, with averaging shown.
4. **Query:** `LEFT JOIN LATERAL (... ORDER BY measured_at DESC LIMIT 1)` per sensor, then `DISTINCT ON (p.code)` per pollutant, ordered by `measured_at DESC NULLS LAST, averaging NULLS LAST, s.id`. Cost stays at one index row per sensor however long the history grows.
5. **Data access:** `CurrentValueRepository` with `JdbcClient`, mapping rows to a record (`numeric` → `BigDecimal`, `timestamptz` → `Instant`, enums cast to text). No `Measurement` entity.
6. **Package:** `pl.powair.measurement` (controller, service, repository, DTOs); F3 history goes there too. It reuses `StationRepository` and `StationNotFoundException`.
7. **404:** `stations.existsById(id)` first, then the query, in one read-only transaction; an existing station without sensors gives `pollutants: []`.
8. **Frontend kept simple (2026-12-05, after the first version):** the source label is in every row instead of one shared line; the section fetches its own data; on the station list, a plain debounce hook, a plain checkbox, no list animation, and no special panels for broken links (filters stay in the URL, and the dimming while loading stays).

## Session check (2026-12-05, local database)

- Kossutha (id 128): 18 entries; 7 with values from the 15:00Z import, all `1g`, `live_api`; 11 manual-only pollutants with only `null`s. PM10 and PM2.5 each have an hourly and a manual sensor; the hourly value wins.
- `measuredAt` `2026-12-05T15:00:00Z` for GIOŚ `16:00` CET, shown as `16:00` in the browser.
- `999999` → 404, `abc` → 400, both `application/problem+json`; the path is in `/v3/api-docs`.
- `EXPLAIN ANALYZE`: `Index Scan Backward using uq_measurements_sensor_time`, one per sensor (20 loops), 0.7 ms.
- Stale: Sosnowiec, ul. Lubelska (id 132), NO and NOx last at 4 Dec 23:00 local: "Stale" badge, muted value, "18 h ago" emphasised.
- 375 px (DevTools emulation): `scrollWidth` 375 on the station and list pages, "All stations" link 44 px. Headless screenshots at `--window-size=375` are cropped from a wider window, so they look clipped on every page; use emulation instead.
- Error: with `/current` blocked, a focus refetch fails after the retries and only the section shows "Couldn't load current values" with "Try again"; the rest of the page stays. "Try again" restores the rows once the request is unblocked.
- Not timed live: the 5-minute `refetchInterval` and the 1-minute age ticker (set in `useCurrentAirQuality` and `useNow(60_000)`).


## Notes and gotchas

- **The query.** "Newest per pollutant" is a classic greatest-n-per-group. Either `DISTINCT ON (p.id) ... ORDER BY p.id, m.measured_at DESC, averaging` or a `LEFT JOIN LATERAL (... ORDER BY measured_at DESC LIMIT 1)` per sensor. Both can use the `(sensor_id, measured_at)` unique index. Start from the station's sensors, so pollutants without data stay in the result (`LEFT JOIN`). Check the plan with `EXPLAIN ANALYZE` once there are a few weeks of data. Not urgent: `measurements` grows by about 3000 rows an hour for the whole country.
- **Many "No data" rows are normal.** At Kossutha 11 of 18 pollutants come only from manual sensors, which have no live data (`API-ERR-100003`). They get values only from the archive import. Don't hide them, and don't treat them as an error.
- **Old archive values.** Once the archive import exists, a manual-only pollutant's newest value may be months old. It's shown with its date and marked stale, which is honest. Don't add a cut-off.
- **0 is a value.** NO at night is often 0 (gios.md). Missing means "no row", never 0. In Java, don't map a missing value to a primitive `double`; in TypeScript, check `value === null`, not `!value`.
- **`numeric(10,3)` → JSON.** A `BigDecimal` from the database comes out as `76.900`. Either is fine; the frontend formats it.
- **Time zones.** The API speaks UTC. The browser shows local time; for users in Poland that's Europe/Warsaw, which differs from GIOŚ's fixed CET in summer. That's correct; don't "fix" it.
- **Source label.** The DoD asks for "GIOŚ, unverified data" on live values. The layout footer already credits GIOŚ; this label is per value, not a replacement.
- **Unit display.** Units are stored as `µg/m3` / `ng/m3`; the existing `Unit` component already renders the superscript.

## Definition of Done

- [x] All acceptance criteria ticked.
- [ ] Backend reviewed with Claude, and every finding either fixed or explicitly accepted.
- [x] No new dependency (none added: `pom.xml` and `package.json` unchanged).
- [x] `docs/schema.dbml` and `V1__init.sql` unchanged.
- [x] DoD F2 boxes ticked in `docs/DoD.md`.
- [ ] Merged to `main` from `feature/current-air-quality`.
