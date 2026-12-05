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
