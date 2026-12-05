# PA-03: Station browser (F1)

| | |
|---|---|
| Feature | F1 Station browser |
| Branch | `feature/station-browser` |
| Owner | Paweł (backend), Claude (frontend, review, help) |
| Size | M: about 2–3 working sessions |
| Depends on | PA-01 (stations, pollutants and sensors are in the database) |

## Why

PA-01 filled `stations`, `pollutants` and `sensors`, but nothing shows them yet. This ticket adds the first public API and the first real views: a station list a user can filter and search on a phone, and a station page with its address, coordinates and what it measures. F2 (current values) and F3 (history) will hang off the station page.

## Scope

### Backend

1. **JPA entities, read-only use** for `stations`, `pollutants` and `sensors`, matching V1 (`ddl-auto=validate` checks them). Lombok is fine for boilerplate. Entities never leave the service layer.
2. **`GET /api/stations`**: paginated station list.

   | Parameter | Meaning | Default / rules |
   |---|---|---|
   | `page` | 0-based page | `0`, at least 0 |
   | `size` | page size | `20`, between 1 and 100 |
   | `q` | search in station name | optional, trimmed; ignores case and Polish diacritics |
   | `city` | city contains | optional, trimmed; ignores case and Polish diacritics |
   | `voivodeship` | exact voivodeship as returned by the API (`ŚLĄSKIE`) | optional, ignores case |
   | `includeInactive` | also return stations with `is_active = false` | `false` |

   - Filters combine with AND.
   - Sorted by name, then id, so pages are stable.
   - Response is our own page DTO, not Spring's `Page`:
     ```json
     { "content": [ { "id", "code", "name", "city", "voivodeship", "street", "active" } ],
       "page": 0, "size": 20, "totalElements": 31, "totalPages": 2 }
     ```
3. **`GET /api/stations/{id}`**: station page data. `id` is our internal id.
   ```json
   { "id", "code", "name", "city", "voivodeship", "street", "latitude", "longitude", "active",
     "pollutants": [ { "code": "PM10", "name": "pył zawieszony PM10", "unit": "µg/m3" } ] }
   ```
   - `pollutants` are the distinct pollutants of the station's sensors, sorted by code.
   - Works for inactive stations too (their history stays reachable for F3).
   - Unknown id: `404` as `ProblemDetail`.
4. **`GET /api/stations/voivodeships`**: the distinct voivodeships of all stations (inactive included, so the filter works with "show inactive"), sorted, as a plain JSON array of strings. Feeds the filter dropdown.
5. **Errors and validation.** Invalid parameters (`size=0`, `page=-1`, non-numeric id) return `400` as `ProblemDetail` through Bean Validation. No stack traces in responses.
6. **Security.** Add the first `SecurityFilterChain`: `GET /api/stations/**`, `/actuator/health` and the OpenAPI/Swagger paths are public. Everything else stays authenticated (F4 builds on it).
7. **OpenAPI.** springdoc generates the spec and Swagger UI for these endpoints.
8. **Bruno.** One request per endpoint under `bruno/PowAir/`, including a filtered list and a 404.

### Frontend

9. **Station list (`/stations`)**, mobile-first:
   - search field (name), city field, voivodeship dropdown, "show inactive" toggle,
   - filters and page live in the URL query string, so a filtered list can be shared and survives a refresh,
   - typing is debounced, so not every keystroke hits the API,
   - each station is a tappable card (name, city, voivodeship, "inactive" badge) linking to its page,
   - pagination with previous/next buttons and "page X of Y",
   - loading, empty ("No stations match these filters") and error states.
10. **Station page (`/stations/:id`)**: name, address (street, city, voivodeship), coordinates, list of measured pollutants with units, "inactive" badge when relevant. Loading, not-found and error states.
11. Voivodeships are shown in Polish lower case (`ŚLĄSKIE` → `śląskie`); the API value is sent back unchanged in filters.

## Out of scope (separate tickets)

- Current values on the station page (F2), history and chart (F3).
- Map of stations (interactive maps are out of scope in DoD).
- Sorting options other than by name.
- Linking sensors to codes and averaging (PA-02).

## Acceptance criteria

- [ ] `GET /api/stations` returns the first 20 active stations sorted by name, with correct `totalElements` and `totalPages`.
- [ ] `q=lodz` finds stations with "Łódź" in the name; `city=krakow` finds Kraków stations.
- [ ] `voivodeship=śląskie` and `voivodeship=ŚLĄSKIE` return the same stations.
- [ ] Filters combine: `voivodeship=ŚLĄSKIE&city=katowice` returns only Katowice stations.
- [ ] Inactive stations are hidden by default and returned with `includeInactive=true`.
- [ ] `GET /api/stations/{id}` returns the station with its pollutants and units; an unknown id returns `404` `ProblemDetail`.
- [ ] `size=0`, `size=101`, `page=-1` and `/api/stations/abc` return `400` `ProblemDetail`.
- [ ] The station endpoints work without logging in; other paths still require authentication.
- [ ] Swagger UI lists the three endpoints with their parameters.
- [ ] Bruno requests exist for all three endpoints.
- [ ] On a 375 px screen: no horizontal scroll, touch targets at least 44 px, filters usable with the on-screen keyboard.
- [ ] The list and the station page have loading, empty/not-found and error states.
- [ ] Refreshing a filtered list keeps the filters and the page.
- [ ] GIOŚ is credited as the data source (already in the layout footer).
- [ ] Tests:
  - [ ] repository/query tests on Testcontainers Postgres: each filter alone, filters combined, diacritics, inactive stations, paging and stable order,
  - [ ] controller tests (`@WebMvcTest`): response shape, defaults, `400` and `404` as `ProblemDetail`,
  - [ ] a security test: station endpoints are public, another path returns `401`.
- [ ] `./mvnw test`, `npm run build` and `npm run lint` pass.

## Decisions (agreed 2026-12-05)

1. **Inactive stations:** hidden from the list by default, shown with `includeInactive=true` (a toggle in the UI). The station page works for them and shows an "inactive" badge.
2. **Diacritics:** search and city filter ignore Polish diacritics with the Postgres `unaccent` extension. This is a schema change: `CREATE EXTENSION IF NOT EXISTS unaccent;` goes into `V1__init.sql` (no deployment yet), noted in `docs/schema.dbml`, and local databases are reset with `docker compose down -v`. No new Maven dependency; the extension ships with the Postgres image.
3. **Voivodeship display:** the database and the API keep the GIOŚ value (`ŚLĄSKIE`); the frontend formats it to lower case for display.
4. **Filter values:** voivodeships come from `GET /api/stations/voivodeships`; city is a free-text field (about 200 cities, too many for a dropdown).

## Notes and gotchas

- `unaccent()` is not `IMMUTABLE`, so it can't be used in a plain index. With about 300 stations a sequential scan is fine; don't add an index.
- Native query or JPQL with a `FUNCTION('unaccent', ...)` call: both work. Keep the filter logic in one place, and pass `null` for unused filters rather than building SQL strings by hand.
- Don't return Spring's `Page` from a controller: its JSON shape is not stable (Spring Data warns about it). Map it to the page DTO.
- `latitude`/`longitude` are `numeric(9,6)`; map them to `BigDecimal` and return them as JSON numbers.
- springdoc is a new dependency: name the reason in the PR description (CLAUDE.md requires it; CLAUDE.md also asks for OpenAPI via springdoc). Pick the springdoc line that supports Spring Boot 4.
- Without a `SecurityFilterChain`, Spring Security protects everything with a generated password, so the frontend gets `401` until rule 6 is in place.
- Station ids in URLs are our internal ids, not GIOŚ ids.

## Definition of Done

- [ ] All acceptance criteria ticked.
- [ ] Code reviewed with Claude (checked against these acceptance criteria), and every finding either fixed or explicitly accepted.
- [ ] No new dependency without a written reason in the PR description.
- [ ] `docs/schema.dbml` updated in the same commit as the `unaccent` change.

## Follow-up: Spring Security (revisit before F4)

The `SecurityFilterChain` in `config/SecurityConfig.java` is a deliberately minimal placeholder: public `GET /api/stations/**`, health and Swagger, everything else `401`. Before or as part of F4 (registration and login), come back to it and decide:

- token type and how it is issued and checked (F4: "Private endpoints return 401 without a valid token"),
- `SessionCreationPolicy.STATELESS` and disabling CSRF, form login and HTTP Basic, which are still Spring's defaults,
- removing the generated default user and password (`UserDetailsServiceAutoConfiguration`),
- `401`/`403` bodies as `ProblemDetail`, like the rest of the API,
- `ApiExceptionHandler` catches every `Exception`, so an `AccessDeniedException` or `AuthenticationException` thrown inside a controller (e.g. from `@PreAuthorize`) would become a `500`; rethrow them from the handler, or map them to `403`/`401`,
- tests for the final rules, replacing `SecurityConfigTest`.
