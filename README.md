# PowAir

[![CI](https://github.com/ktotopawel/powair/actions/workflows/ci.yml/badge.svg?branch=main)](https://github.com/ktotopawel/powair/actions/workflows/ci.yml)

Browse Polish air quality data from GIOŚ: stations, current readings, history charts and personal threshold alerts.

Data source: [GIOŚ](https://powietrze.gios.gov.pl/) (Główny Inspektorat Ochrony Środowiska).

> Work in progress. Setup, data import and known limitations will be documented here as the project is built. See [docs/DoD.md](docs/DoD.md) for the scope.

## Local setup (so far)

```bash
cp .env.example .env
docker compose up -d
```

## Data import

**Live import (hourly).** The backend asks GIOŚ for the latest values of every sensor of an active station each hour at `:30` (Polish time). Each response is stored in MongoDB first (`gios_raw_responses`) and only then written to the `measurements` table, so Postgres never holds a value without its raw copy. The import needs the stations and sensors from the weekly metadata sync; on an empty database start once with `POWAIR_GIOS_SYNC_RUN_ON_STARTUP=true`.

| Setting | Default | Meaning |
|---|---|---|
| `powair.gios.live.enabled` | `true` | Hourly import on/off |
| `powair.gios.live.cron` | `0 30 * * * *` | When the hourly import runs (`Europe/Warsaw`) |
| `powair.gios.live.run-on-startup` | `false` | Also run once when the app starts |
| `powair.gios.live.reprocess-on-startup` | `false` | Rebuild `measurements` from MongoDB on startup, without calling GIOŚ |
| `powair.gios.sync.voivodeship` | empty | Limit the metadata sync and the live import to one voivodeship (e.g. `ŚLĄSKIE`) for local runs |

**Reprocessing.** With `reprocess-on-startup=true` the app replays every stored successful `data/getData` response, oldest first, through the same code as the hourly import. It is safe to run any number of times. If the live import is also set to run on startup, reprocessing runs first.

## Known limitations

- **Reprocessing reaches back 90 days.** Raw responses expire from MongoDB after 90 days (TTL index), so older live data can't be rebuilt from Mongo.
- **Reprocessing a full country takes time.** About 3 million stored responses after 90 days; expect an hour or two. It runs in the background and logs progress every 10,000 documents.
- **Outages longer than 3 days leave a gap.** `getData` only returns the last 3 days, so the hours before that are filled only by the next yearly archive.
- **Late values can be missed.** If GIOŚ first publishes an hour as empty and fills it after the import window has moved past it, that hour stays empty until the yearly archive.
- **Manual sensors have no live data.** GIOŚ publishes them 4–8 weeks late and only in the archive; the live import skips them.
