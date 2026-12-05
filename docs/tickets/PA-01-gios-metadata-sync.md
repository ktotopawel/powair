# PA-01: Sync stations, pollutants and sensors from the GIOŚ API

| | |
|---|---|
| Feature | F7 Data import (first slice), unblocks F1 |
| Branch | `feature/gios-metadata-sync` |
| Owner | Paweł (implementation), Claude (review, help) |
| Size | M: about 2–3 working sessions |

## Why

Every other feature needs to know which stations exist and what they measure. The station browser (F1) has nothing to show, the live import has no sensor ids to call, and alerts have no pollutants to pick. This ticket fills `stations`, `pollutants` and `sensors` from the API, saves every raw response to MongoDB, and can be re-run safely.

## Scope

1. **GIOŚ API client** for two endpoints:
   - `station/findAll`
   - `station/sensors/{stationId}`

   Both use `size=500` and follow pagination using `totalPages`, not `links.next`. Base URL comes from configuration.
2. **Rate limiting.** Metadata endpoints allow 2 requests per minute. The client must never go above that. A full sync is 1 + 287 requests, roughly 2.5 hours, so it runs in the background and must not block application startup.
3. **Raw landing zone.** Before any parsing, every response, including errors, is saved to the MongoDB collection `gios_raw_responses`:
   ```
   { _id, endpoint, params, httpStatus, fetchedAt, importRunId, payload, rawBody, error }
   ```
   `payload` holds a JSON body, `rawBody` a body that is not JSON. A call that gets no response (timeout, connection error) is saved with `httpStatus: null` and the reason in `error`.
   The collection has two indexes: `{ endpoint: 1, fetchedAt: -1 }` and a TTL index on `fetchedAt` (90 days).
4. **Normalization into Postgres**, matched on GIOŚ ids:

   | Table | Match on | Fill |
   |---|---|---|
   | `stations` | `external_id` | `code`, `name`, `city`, `voivodeship`, `street`, `latitude`, `longitude`; coordinates are parsed from strings |
   | `pollutants` | `code` (`Wskaźnik - kod`) | `name` (`Wskaźnik`), `unit` per the Units table in `docs/gios.md` |
   | `sensors` | `external_id` | `station_id`, `pollutant_id`; `code` and `averaging` stay NULL (PA-02 fills them) |

   - A station missing from `findAll` that is already in the database gets `is_active = false`. It is never deleted.
5. **Re-running is safe.** A second run with the same GIOŚ data changes nothing: same row counts, no duplicates, no errors.
6. **Failure handling.** If GIOŚ is down, returns 5xx, times out or sends invalid JSON:
   - log it with the endpoint and the status,
   - skip that station and continue the run,
   - never crash the application.

   A failed `findAll` aborts the run without touching existing data.
7. **Dev convenience.** A configuration property limits the sync to one voivodeship (e.g. `ŚLĄSKIE`, about 30 stations, about 15 minutes), so local runs don't take hours.

## Out of scope (separate tickets)

- Measurements of any kind: live `getData` import, zip archive import.
- Linking sensors to codes and averaging (`getData` code, manual-sensor detection, metadata xlsx), planned as PA-02.
- Stations that exist only in the archive (mobile and closed); they arrive with the zip import.
- Public REST endpoints for stations (that is F1, PA-03).
- "Reprocess from raw" command; it comes with the measurement import.

## Acceptance criteria

- [ ] Running the sync against the real API with the voivodeship filter fills `stations`, `pollutants` and `sensors` for that voivodeship.
- [ ] Running it a second time leaves the row counts in all three tables unchanged.
- [ ] Every API call has a matching document in `gios_raw_responses`, including failed calls with their HTTP status.
- [ ] Both MongoDB indexes exist, the TTL one with 90 days.
- [ ] No more than 2 metadata requests per minute, visible in the logs as request timestamps.
- [ ] A station that disappears from `findAll` becomes `is_active = false`, and its sensors and history stay.
- [ ] A GIOŚ error for one station is logged and the run continues with the next station.
- [ ] The application starts and serves `/actuator/health` while a sync is running.
- [ ] Tests, all offline and without calling GIOŚ:
  - [ ] parsing `station-findAll.json` and `station-sensors-814.json` from `src/test/resources/gios/` gives the expected values (Katowice Kossutha: code `SlKatoKossut`, coordinates `50.264611, 18.975028`, 20 sensors, two of them PM10),
  - [ ] integration test (Testcontainers Postgres + Mongo, GIOŚ HTTP mocked with the sample files): two runs give the same row counts,
  - [ ] integration test: a 500 for one station's sensors is recorded in Mongo and does not stop the others.
- [ ] `./mvnw test` passes.
- [ ] Bruno: requests for both GIOŚ endpoints exist under `bruno/GIOS/`.
- [ ] `docs/gios.md` is updated if the implementation finds anything new about the API.

## Decisions (agreed 2026-10-25)

1. **Trigger:**
   - A weekly `@Scheduled` job.
   - An optional run on startup, only when a flag is set (e.g. `powair.gios.sync.run-on-startup=true` or `--powair.gios.sync.run-on-startup=true`). There is no automatic run on an empty database.
   - Both run in the background.
   - `powair.gios.sync.enabled=false` turns the sync off entirely, for tests and offline work.
   - No HTTP trigger, because there is no admin role.
2. **Writing to Postgres:**
   - Importers write with native `INSERT ... ON CONFLICT (...) DO UPDATE` through `JdbcClient`.
   - JPA entities are for the rest of the app (F1–F6 reads and CRUD). This ticket needs no entities.
3. **Rate limiting:**
   - A small class of our own that remembers the time of the last request and waits until the minimum interval has passed (30 s for metadata, configurable).
   - Clock and waiting are injected, so tests don't sleep.
   - There is one instance per limit group: metadata/archival now, current data later.
   - No library.
4. **HTTP client:**
   - `RestClient`, returning status and raw body as `String` for every response, errors included.
   - The service saves that to Mongo first, then parses it with Jackson.
   - Tests mock GIOŚ with `MockRestServiceServer`.
5. **Pollutant units:**
   - A hard-coded map in code: As, Cd, Ni, BaP, BaA, BbF, BjF, BkF, DBahA, IP and Hg are ng/m³, everything else is µg/m³. CO is stored in µg/m³ because the zip import converts it.
   - The sync sets `unit` on insert and update.
   - The future zip import checks each file's `Jednostka` row against this map and fails loudly on a mismatch.

## Notes and gotchas

- JSON keys are Polish, with spaces and diacritics (`"WGS84 φ N"`, `"Wskaźnik - kod"`). Map them explicitly with `@JsonProperty`; don't rely on naming strategies.
- `@context` appears twice in each response. Ignore unknown properties at the envelope level.
- Coordinates and some ids come as strings. Parse into `BigDecimal`, not `double`.
- `Ulica` can be null.
- Voivodeship comes upper-case (`ŚLĄSKIE`). Decide whether to store it as is or normalize it; F1 filters on it.
- Testing the rate limit with real waits makes tests slow. Make the clock or the wait injectable so tests can run without sleeping.
- Use the real limits, not guesses. If GIOŚ starts returning 429, log it and treat it like any other failure.

## Definition of Done

- [ ] All acceptance criteria ticked.
- [ ] Code reviewed with Claude, and every finding either fixed or explicitly accepted.
- [ ] No new dependency without a written reason in the PR description.
- [ ] `docs/schema.dbml` and `V1__init.sql` unchanged, or changed with prior agreement.
- [ ] Merged to `main` from `feature/gios-metadata-sync`.
