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
9. **Source label:** "Source: GIOŚ, unverified data" for live values, "GIOŚ, verified data" for archive values. One line under the section when all rows share a source, per row when they differ.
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

- [ ] `GET /api/stations/{id}/current` for Katowice Kossutha returns 18 pollutant entries. Those with live data (PM10, PM2.5, NO, NO2, NOx, O3, SO2…) have a value from the last import; the manual-only ones (BaP, As, Cd…) have `null` values.
- [ ] PM10 at Kossutha has two sensors (hourly and manual); the entry shows the hourly value with `averaging: "1g"`.
- [ ] No entry has `value: 0` unless GIOŚ sent 0 for that hour.
- [ ] `measuredAt` is UTC: GIOŚ `15:00` CET is `14:00:00Z`.
- [ ] Unknown id returns `404`, `abc` returns `400`, both as `ProblemDetail`; the endpoint works without logging in.
- [ ] Swagger UI lists the endpoint; Bruno requests exist.
- [ ] The station page shows the values with unit, local time and age, and the source label.
- [ ] Pollutants without data say "No data", grouped after those with values.
- [ ] A value older than 6 h is marked stale. To check: stop the live import, or open an inactive station.
- [ ] Ages update while the page stays open; values refetch after 5 minutes and on tab focus.
- [ ] Loading and error states work for the section on its own (error check: stop the backend after the page has loaded, then refocus the tab).
- [ ] On a 375 px screen: no horizontal scroll, touch targets at least 44 px.
- [ ] Tests:
  - [ ] repository/query test on Testcontainers Postgres: newest value per pollutant, two sensors for one pollutant (newest wins, `1g` wins a tie), a pollutant with no data, a real 0, an inactive station;
  - [ ] controller test (`@WebMvcTest`): response shape with nulls, `404` and `400` as `ProblemDetail`;
  - [ ] security test: the endpoint is public.
- [ ] `./mvnw test`, `npm run build` and `npm run lint` pass (CI green once PA-04 is in).

## Decisions (agreed 2026-12-05)

1. **Separate endpoint** `GET /api/stations/{id}/current`, not a field in station details: details can be cached for long, current values refresh on their own.
2. **Age and stale are computed in the frontend** from `measuredAt`; the API returns no `stale` flag.
3. **One entry per pollutant**, newest value among its sensors, with averaging shown.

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

- [ ] All acceptance criteria ticked.
- [ ] Backend reviewed with Claude, and every finding either fixed or explicitly accepted.
- [ ] No new dependency (none expected on either side).
- [ ] `docs/schema.dbml` and `V1__init.sql` unchanged.
- [ ] DoD F2 boxes ticked in `docs/DoD.md`.
- [ ] Merged to `main` from `feature/current-air-quality`.
