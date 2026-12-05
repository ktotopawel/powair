# PA-05: Hourly live import of measurements from the GIOŚ API

| | |
|---|---|
| Feature | F7 Data import (live slice), first step of PA-02; unblocks F2, F3 (recent data) and F6 |
| Branch | `feature/live-import` |
| Owner | Paweł (implementation), Claude (review, help) |
| Size | M–L: about 3 working sessions |
| Depends on | PA-01 (sensors with GIOŚ ids are in the database) |

## Why

`measurements` is still empty. F2 (current values) has nothing to show, F3 has no recent history, and F6 has nothing to evaluate alerts against. This ticket fetches the latest hourly values for every sensor once an hour, stores the raw responses in MongoDB, inserts new values into Postgres without duplicates, and can rebuild `measurements` from MongoDB without calling GIOŚ. Since `getData` also returns the sensor code, it fills `sensors.code` and `sensors.averaging` for automatic sensors along the way: step 1 of "Sensor identification" in `docs/gios.md`, which was planned as part of PA-02.

## Scope

1. **Client method** `GiosClient.fetchCurrentData(sensorId, size)` for `data/getData/{sensorId}?size={size}`.
   - Its own rate limiter for the "current data" group, separate from the metadata one (PA-01 decision 3). GIOŚ allows 1500 requests/min; use a configurable minimum interval of 50 ms (1200/min) for a safety margin.
   - Same shape as the metadata calls: status and raw body for every response, `noResponse` on timeout or connection error.
2. **Which sensors.** Every sensor that has an `external_id` and belongs to an active station, about 1400 for the whole country (206 for Śląskie locally). The voivodeship filter from PA-01 (`powair.gios.sync.voivodeship`) also applies here, for local runs.
3. **How many rows to ask for (agreed: fetch only what is new).** `getData` has no date parameters (only `page`, `size`, `sort`), and returns rows newest first. So for each sensor:
   - `size = hours between now and the sensor's latest stored measured_at + 3`, capped at 72 (the 3-day window);
   - 72 when the sensor has no measurement yet.

   Normal hours cost 3–4 rows per sensor. After an outage the window grows by itself and fills the gap, up to 3 days back.
4. **Raw landing zone.** Every response, errors included, goes to `gios_raw_responses` before parsing, with the run's `importRunId` (reuse `GiosRawResponseStore`). `params` must contain the GIOŚ sensor id, so a stored response can be reprocessed (item 9).
5. **Parsing.**
   - List key `Lista danych pomiarowych`, fields `Kod stanowiska`, `Data`, `Wartość`.
   - `Data` is `yyyy-MM-dd HH:mm:ss` in fixed UTC+01:00 all year (`docs/gios.md`, Time zones), stored as `timestamptz`. The label is the end of the averaging hour; store it as is.
   - `Wartość: null` means no row (never 0).
   - Two rows with the same `Data` in one response (spring DST bug): drop both and log (gios.md decision 6).
6. **Writing measurements.**
   - `INSERT ... ON CONFLICT (sensor_id, measured_at) DO NOTHING RETURNING id` through `JdbcClient`, as in PA-01.
   - `data_source_id` is the seeded `live_api` row; look it up, don't hard-code the id.
   - The import returns the ids of the rows it actually inserted. Nothing uses them yet; F6 will evaluate alerts against exactly these.
7. **Sensor code and averaging.** From `Kod stanowiska` (`SlKatoKossut-PM10-1g`):
   - set `sensors.code` when it is NULL, and `averaging` from the suffix (`-1g` → `1g`, `-24g` → `24g`);
   - if the sensor already has a different code, keep it and log a warning;
   - if another sensor already owns that code (unique constraint), log it and skip the code update; the measurements are still imported.
8. **Manual sensors.** HTTP 400 with `"error_code": "API-ERR-100003"` means "manual sensor, no live data": count it as skipped, not failed. Log at debug level, since it happens every hour for the same sensors. The raw response is still saved.
9. **Reprocessing from MongoDB (agreed: startup flag).** With `powair.gios.live.reprocess-on-startup=true`, the app reads the stored `data/getData` responses with HTTP 200 from Mongo, oldest first, and runs them through the same parse and insert code as items 5–7.
   - No GIOŚ call.
   - Never creates notifications (once F6 exists).
   - Thanks to `DO NOTHING` it is safe to run any number of times. Use case: a parser bug was fixed, or Postgres was wiped while Mongo was kept.
   - Runs in the background, like the PA-01 sync.
10. **Trigger.**
    - `@Scheduled` cron, hourly, configurable; default minute `:30` (`0 30 * * * *`, zone `Europe/Warsaw`). Values for the hour ending at `:00` were already there at `:25` on 2026-12-05; a measurement of the exact publication minute is still running and may adjust the default.
    - Optional run on startup: `powair.gios.live.run-on-startup`.
    - `powair.gios.live.enabled=false` turns it off (tests, offline work).
    - A run that is still going when the next one is due is skipped, not started twice (same guard as `GiosMetadataSyncScheduler`). The hourly import and reprocessing share that guard.
11. **Failure handling.**
    - One sensor fails (5xx, timeout, invalid JSON): log endpoint, sensor and status, continue with the next one.
    - **GIOŚ is down:** after 10 failed calls in a row (no response or 5xx), abort the run and log it. The next hourly run tries again. Without this, 1400 calls × 60 s read timeout keep one run busy for a day.
    - The application never crashes and keeps serving requests.
12. **Logging.** One summary line per run: run id, sensors asked, rows inserted, manual skipped, failed, aborted or not, duration.

## Out of scope (separate tickets)

- Zip archive import, and "archive overwrites live" (archival import ticket).
- Linking manual sensors through the metadata xlsx (PA-02 step 2; needs an xlsx parser, which the archival import needs too).
- Evaluating alert rules and creating notifications (F6). This ticket only returns the inserted ids.
- REST endpoints and UI for measurements (F2, F3).
- An import-run table in Postgres (decided: logs and `importRunId` in Mongo are enough).

## Acceptance criteria

- [x] With the voivodeship filter set to `ŚLĄSKIE`, one run fills `measurements` for the automatic sensors of Śląskie, with `data_source_id` = the `live_api` source.
- [x] Timestamps are right: GIOŚ `2026-10-25 14:00:00` is stored as `2026-10-25 13:00:00+00`.
- [x] A second run straight after the first inserts 0 rows and returns 0 ids.
- [x] After the first full run, a normal hourly run asks for at most a few rows per sensor (visible in the logged `size` or the Mongo `params`).
- [x] No `null` value is stored; no 0 appears where GIOŚ sent `null`.
- [x] Manual sensors (`API-ERR-100003`) are reported as skipped, not failed, and their responses are in Mongo.
- [x] Automatic sensors get `code` and `averaging` from `Kod stanowiska`.
- [x] Every request has a matching document in `gios_raw_responses`.
- [x] Requests stay under 1500/min.
- [x] With GIOŚ unreachable, the run aborts after 10 consecutive failures, the next run starts on schedule, and `/actuator/health` stays up. Checked 2026-12-05 with an unreachable base URL: aborted after 10 calls (`GIOS_UNAVAILABLE`), health `UP`; the guard is released after an aborted run (`GiosLiveImportSchedulerTest`).
- [x] Reprocessing: truncate `measurements`, start with `reprocess-on-startup=true` and the live import off: the rows come back from Mongo with no HTTP call to GIOŚ. Checked 2026-12-05 on the local database (`TRUNCATE measurements CASCADE`, because `notifications` references it): 238 documents, 7660 rows back, 0 failed, 5 s; also covered by `GiosLiveImportIntegrationTest`.
- [x] Tests, all offline:
  - [x] parsing `data-getData-5376.json`: 63 rows, code `SlKatoKossut-PM10-1g`, newest `2026-10-25 14:00` CET;
  - [x] time zone: fixed +01:00 in summer and winter;
  - [x] handmade fixtures (`data-getData-handmade-*.json`): `null` value, duplicated `Data` label, summer timestamp, two different codes, malformed `Data`, empty list;
  - [x] row-count calculation from the latest stored timestamp, with an injected `Clock` (no data → 72, 1 h ago → 4, 5 days ago → 72);
  - [x] integration test (Testcontainers + `@MockitoBean GiosClient` serving fixtures, decision 6): two runs give the same `measurements` count, the second returns no ids;
  - [x] integration test: `API-ERR-100003` for one sensor and a 500 for another: both recorded in Mongo, the rest imported;
  - [x] integration test: 10 consecutive failures abort the run;
  - [x] integration test: reprocessing from Mongo rebuilds `measurements` with no interaction with the mocked `GiosClient`;
  - [x] `GiosClientTest` (`MockRestServiceServer`): `fetchCurrentData` sends `sensorId` and `size`, and uses the data rate limiter, not the metadata one;
  - [x] a sensor whose code is already owned by another sensor still gets its measurements inserted.
- [x] `./mvnw test` passes (and CI, once PA-04 is merged).
- [x] Bruno: `bruno/GIOS/data.bru` uses a small `size`, like the import does.
- [x] `docs/gios.md` updated with what this ticket learned (row-count window, publication minute, first real CO value and its unit).

## Decisions (agreed 2026-12-05)

1. **Existing rows:** `ON CONFLICT DO NOTHING`. Checked on 2026-12-05: `getData` values for 23–25 October were identical six weeks later (63 of 63 hours), so GIOŚ doesn't revise live values in the API. Verified data only arrive with the yearly zip, which overwrites live data (gios.md decision 6). Late values (an hour first sent as `null`, filled later) simply arrive as new rows.
2. **Fetch only what is new:** per-sensor `size` from the latest stored timestamp (scope item 3), instead of always 72 rows. That cuts the Mongo volume about threefold (2.4 KB vs 7.7 KB per response, measured).
3. **Reprocessing:** a startup flag, not automatic detection.
4. **Import runs:** logs and `importRunId` in Mongo; no Postgres table, no schema change.
5. **Schedule:** hourly at a configurable minute, default `:30`.
6. **Integration tests mock `GiosClient`** with `@MockitoBean` (as in `GiosMetadataSyncTest`), returning `GiosRawResponse` built from fixtures; "no call to GIOŚ" is `verifyNoInteractions`. The HTTP side of `fetchCurrentData` is covered by `GiosClientTest` with `MockRestServiceServer`. Reason: `GiosClientConfig` builds its own `RestClient`, so a mock server can't be bound inside the Spring context without changing the config.
7. **Sensor code update never throws.** `UPDATE sensors SET code = …, averaging = … WHERE id = :id AND code IS NULL AND NOT EXISTS (SELECT 1 FROM sensors WHERE code = :code)`; when it updates 0 rows, find out why (different code already set, or code owned by another sensor) and log it. Reason: a unique violation inside the per-sensor transaction aborts it in Postgres and would roll back the measurements too. One writer thread, so no race.
8. **Outage counter:** no response and 5xx increment it; any HTTP response below 500 (200, manual 400, other 4xx) resets it to 0, because it proves GIOŚ is answering.
9. **Package:** everything of the live import (parser, row count, import, writer, scheduler) lives in `pl.powair.gios.live`. The GIOŚ JSON mapping stays in `pl.powair.gios.dto` (`GiosMeasurement`, `GiosMeasurementListResponse`).
10. **`Data` stays a `String` in the DTO**; the parser converts it with `LocalDateTime.parse(…).atOffset(ZoneOffset.ofHours(1)).toInstant()`, so the time zone is in one visible, tested place.
11. **Parser output:** `LiveData(String sensorCode, List<LiveRow> rows)`, `LiveRow(Instant measuredAt, BigDecimal value)`, already without nulls and duplicated labels. `sensorCode` is `null` when the list is empty. The writer knows nothing about the GIOŚ format.
12. **Averaging:** Java enum (`1g`, `24g`) parsed from the code suffix. Unknown suffix: the code is still stored, `averaging` stays NULL, log a warning.
13. **Row count:** `size = clamp(fullHours(latest → now) + 3, 3, 72)`, hours rounded down (`Duration.toHours`); a zero or negative duration (clock skew) gives 3. No measurement yet: 72.
14. **Client:** `fetchMetadata` becomes a private `fetch(GiosRateLimiter, endpoint, uri, params)` shared by all calls; `fetchCurrentData` passes the data limiter.
15. **Logging:** per-request logs of `data/getData` at debug, metadata requests stay at info; the per-run summary is info.
16. **Malformed response:** an unparsable `Data` or two different `Kod stanowiska` in one response reject the whole response (the parser throws). The sensor counts as failed but doesn't touch the outage counter; the raw response is in Mongo for reprocessing after a fix.
17. **Scheduler:** one `GiosLiveImportScheduler`, always created (no `@ConditionalOnProperty`). The hourly and startup triggers return early when `enabled=false`; reprocessing (session 3) hooks into the same class and the same "already running" guard. Rows are inserted one by one; run counters are local variables of `run()`.
18. **Data flow is API → Mongo → Postgres.** Each response is saved to `gios_raw_responses`, read back by its id, and only the stored document is parsed (`payload.toJson()`) and written to Postgres. The hourly import and reprocessing therefore share one method (`GiosLiveImport.process(document, sensor, sourceId)`), and the BSON round trip runs every hour instead of only during reprocessing (covered by a parser test).
19. **MongoDB failure aborts the run.** If saving or reading back a raw response fails, the run stops with `RAW_STORE_FAILED`; the next run catches up through the row-count window. Postgres never holds a measurement that has no raw copy in Mongo.

20. **Reprocessing replays everything in Mongo:** every stored `data/getData` response with a 2xx status whose sensor exists in the database, regardless of whether its station is active or matches the voivodeship filter. Responses of unknown sensors are counted and skipped.
21. **Both startup flags:** with `reprocess-on-startup` and `run-on-startup` both set, one background task runs reprocessing first and the live import after it, so the import only asks GIOŚ for what is still missing. A failing reprocessing doesn't stop the import.
22. **Reprocessing speed:** no optimisation; a progress line every 10,000 documents, and the expected duration (1–2 h for the whole country after 90 days) is a known limitation in README.

## Notes and gotchas

- **MongoDB volume.** About 1400 sensors × 24 runs × ~2.4 KB is about 80 MB a day before compression; with the 90-day TTL from PA-01 that's several GB on a laptop. Watch `db.gios_raw_responses.stats()` after a day of running. If it's a problem, a shorter TTL just for `data/getData` is the lever (decide then, not now). Reprocessing only reaches back as far as the TTL: note it in README as a known limitation.
- **Gap left behind:** if the latest hour arrives but an hour in the middle was `null` and is filled even later, the window may already have moved past it. The zip fills it next year. Acceptable; don't build anything for it.
- **Outage longer than 3 days** leaves a gap the API can't fill (`getData` only goes back 3 days). Also README, known limitations.
- **Cron zone vs data zone.** The cron runs in `Europe/Warsaw`; the data is always UTC+01:00. Never mix the two when parsing.
- **`numeric(10,3)`**: map values to `BigDecimal`. GIOŚ sends up to one or two decimals; don't go through `double`.
- **CO:** gios.md says the unit of CO in the API is unverified. When the first CO value comes in, check it against what a µg/m³ value should look like (hundreds, not single digits) and note the result.
- **Inactive stations** are not polled. Sensors of an active station that are missing from GIOŚ just fail like any other sensor.
- **The spring DST bug** only shows in late March; the handmade fixture is the only way to test it now.
- **Transactions:** one small transaction per sensor is enough. Don't wrap the whole run in one transaction, or one bad sensor rolls back everything.
- **Tests must never call GIOŚ.** The metadata sync was only safe in tests because its cron is weekly; an hourly cron in a `@SpringBootTest` that happens to run at `:30` would hit GIOŚ. `src/test/resources/config/application.properties` sets `powair.gios.live.enabled=false`. It must be under `config/`: a `src/test/resources/application.properties` would shadow the main one on the test classpath, while `config/` is loaded on top of it.
- **`enabled` must not remove the scheduler bean.** Reprocessing has to work with the live import off (acceptance criteria), so don't put `@ConditionalOnProperty(live.enabled)` on the class that also owns reprocessing; let `enabled` gate only the cron and `run-on-startup`.
- **One query for the sensor list.** Fetch the sensors to poll together with their `max(measured_at)` in one query (LEFT JOIN + GROUP BY; the unique index on `(sensor_id, measured_at)` makes it cheap), not one query per sensor.
- **`@Transactional` needs a proxy.** The per-sensor write must be a public method on another bean (like `GiosMetadataWriter`); calling it from inside the same class silently runs without a transaction.
- **Reprocessing reads with `MongoTemplate.stream`**, not `findAll`: 90 days of responses don't fit in memory. Filter `endpoint = "data/getData"`, `httpStatus = 200`, sort `fetchedAt` ascending (covered by the `endpoint_fetchedAt` index).
- **Stored payload is BSON, not the original string.** `GiosRawResponseStore` saves `Document.parse(body)`, so `Wartość` is stored as a BSON double. Feed `payload.toJson()` into the same parser and check in a test that `6.7` comes back as exactly `6.7`. The GIOŚ sensor id comes from `params.sensorId`; map it to the internal sensor id and skip (log) sensors no longer in the database.
- **Log level.** Per-request logs for `data/getData` go to debug; 1400 INFO lines an hour drown everything else. The per-run summary (scope item 12) stays at INFO.
- **Startup order:** the metadata sync (PA-01) creates the sensors. On an empty database the live import has nothing to do until the first sync has run; that's fine, log "0 sensors".

## Session 2 check (2026-12-05, Śląskie, 206 sensors)

- First run: 206 asked, 7660 rows inserted, 87 manual skipped, 0 failed, 21 s; 119 sensors got `code` and `averaging = 1g`; every request has a Mongo document (119 × 200, 87 × 400).
- Time zone: GIOŚ `2026-12-05 16:00:00` stored as `15:00:00+00`.
- Second run straight after: 0 rows inserted; `size` was 3 for 109 sensors, 4 for 8, 20 for 2 sensors whose data stopped 17 h earlier, and 72 for the 87 manual sensors (they never get measurements, so the window never shrinks; the 400 is cheap).
- Three stored values are 0: GIOŚ really sent `0` (NO at night, `SlCzestoBacz-NO-1g`), no `null` was stored.
- **CO in the API is µg/m³**: values 332–573 for Śląskie in December. To be written into `docs/gios.md` (decision 2 there).

## Definition of Done

- [x] All acceptance criteria ticked.
- [ ] Code reviewed with Claude, and every finding either fixed or explicitly accepted.
- [x] No new dependency without a written reason in the PR description (none added: `pom.xml` unchanged).
- [x] `docs/schema.dbml` and `V1__init.sql` unchanged (no schema change expected).
- [ ] Merged to `main` from `feature/live-import`.
