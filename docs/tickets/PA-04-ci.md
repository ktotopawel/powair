# PA-04: CI for backend and frontend

| | |
|---|---|
| Feature | Cross-cutting (quality gate for every later ticket) |
| Branch | `feature/add-ci` |
| Owner | Paweł (backend config fix, review, branch protection approval), Claude (workflow) |
| Size | S: one working session |
| Depends on | nothing |

## Why

Nothing checks a pull request today except the Claude review. `./mvnw test`, `npm run lint` and `npm run build` run only when someone remembers to run them locally, and `main` accepts anything. Every ticket from here on (imports, F2–F6) adds code that the previous tests should protect. This ticket adds one GitHub Actions workflow that builds and tests both halves on every pull request and on `main`, and makes a red result block the merge.

## Scope

0. **Backend tests pass without `.env`** (Paweł). Today they don't: on a clean checkout 21 of 168 tests error in 4 `@SpringBootTest`/`@DataMongoTest` classes (`PowairApplicationTests`, `OpenApiTest`, `GiosRawResponseIndexesTest`, `GiosMetadataSyncTest`) with `Database name must not contain slashes, dots, spaces, quotes, or dollar signs`. `spring.mongodb.database=${MONGO_DB}` has no default, so the literal `${MONGO_DB}` becomes the database name. `@ServiceConnection` replaces the host and port, not the database name.
   - Give the non-secret names a default in `application.properties`: `${MONGO_DB:powair}`, `${POSTGRES_DB:powair}`.
   - Passwords and users keep no default.
   - Check: delete or rename `../.env` (or use a fresh worktree) and run `./mvnw test`.
1. **Workflow `.github/workflows/ci.yml`**, named `CI`.
   - Triggers: `pull_request` targeting `main`, and `push` to `main`.
   - `concurrency` per branch with `cancel-in-progress: true`, so a new push cancels the old run.
   - `permissions: contents: read`, nothing more.
2. **Job `backend`** (`ubuntu-latest`, working directory `backend/`):
   - `actions/setup-java` with Temurin 25 and the Maven cache,
   - `./mvnw -B verify`: compiles and runs all tests, Testcontainers included (the runner has Docker),
   - on failure, upload `backend/target/surefire-reports/` as an artifact so a failing test can be read without rerunning it.
3. **Job `frontend`** (`ubuntu-latest`, working directory `frontend/`):
   - `actions/setup-node` with Node 24 (same as `frontend/Dockerfile`) and the npm cache keyed on `frontend/package-lock.json`,
   - `npm ci`, `npm run lint`, `npm run build` (the build runs `tsc -b`, which is the type check).
4. **The two jobs run in parallel** and do not depend on each other.
5. **Branch protection on `main`**: the `backend` and `frontend` checks must pass before a pull request can be merged. Set through GitHub settings (or `gh api`), not in the repository. The Claude review is not a required check.
6. **README**: a CI status badge at the top.

## Out of scope

- CD of any kind: no image push, no deployment (decided, there is no server).
- Frontend unit tests or a test runner (Vitest etc.); the frontend check is lint plus type-checked build (decided).
- Building the Docker images in CI.
- Changes to `claude.yml` (the `@claude` mention workflow).
- Coverage reports, static analysis services, dependency bots.

## Acceptance criteria

- [ ] A pull request to `main` starts `CI` with two jobs, `backend` and `frontend`, running in parallel.
- [ ] `backend` runs the full test suite including the Testcontainers tests, and fails when a test fails.
- [ ] `frontend` fails on a lint error and on a TypeScript error.
- [ ] A second push to the same pull request cancels the run still in progress.
- [ ] A merge to `main` runs `CI` again on `main`.
- [ ] Warm-cache runs are noticeably faster than the first one (Maven and npm caches are hit, visible in the setup step logs).
- [ ] A failing backend test leaves a `surefire-reports` artifact on the run.
- [ ] `main` is protected: a pull request with a red `backend` or `frontend` check cannot be merged.
- [ ] No test calls the real GIOŚ API, and the suite passes on a clean checkout without `.env`.
- [ ] README shows the CI badge.
- [ ] Proof of the gate: the ticket's pull request shows one deliberately red run (e.g. a temporary lint error) followed by a green one; the temporary change is reverted before merge.

## Decisions (agreed 2026-12-05)

1. **Frontend check:** `npm run lint` and `npm run build` only. No test runner, no new dependency.
2. **No CD:** CI only. Images are built locally with `docker compose up --build`.
3. **Merge gate:** `backend` and `frontend` are required status checks on `main`.
4. **Config without `.env`:** non-secret names (database names) get defaults in `application.properties`; secrets don't. Rejected: a test-only override (every new test base would have to remember it) and copying `.env.example` in CI (a fresh local clone would still fail).
5. **Lint warnings fail the build:** `npm run lint` is `oxlint --deny-warnings`, locally and in CI. Without it oxlint exits 0 on warnings and only `react/rules-of-hooks` (configured as `error`) would block a merge.
6. **Claude review runs only after green CI:** the review moved from `claude-code-review.yml` into `ci.yml` as job `claude-review` with `needs: [backend, frontend]`, pull requests only. A red check or a newer push (concurrency) means no review and no tokens spent. Rejected: `workflow_run`, which runs in the context of `main`, needs the PR number dug out by hand and is not cancelled by a newer push. The review job is not a required check.

## Notes and gotchas

- **`backend/mvnw` is stored without the executable bit** (`git ls-files -s` shows `100644`). On Linux, `./mvnw` fails with `Permission denied`. Fix it in the repository with `git update-index --chmod=+x backend/mvnw`, not with a `chmod` step in the workflow, so that a Linux clone works too.
- **No `.env` on the runner.** See scope item 0. Verified 2026-12-05 in a fresh worktree: Postgres is fine (its whole URL is replaced by `@ServiceConnection`), Mongo is not. Any new property without a default that is read at startup will break CI the same way.
- **Required checks and path filters don't mix.** If a job is skipped by `paths:`, the required check never reports and the pull request waits forever. Don't add path filters to `ci.yml`.
- **Required check names are job names.** Renaming a job later means updating branch protection too.
- **Keep the GIOŚ sync off in tests.** `run-on-startup` is `false` by default and the cron is weekly, so tests don't call GIOŚ today. Any future test that enables the sync must mock GIOŚ (`MockRestServiceServer`), as PA-01's tests do.
- Pin actions to a major version (`@v4`, `@v5`), the same as the Claude workflows.
- Branch protection is free for public repositories; the repo is public.

## Definition of Done

- [ ] All acceptance criteria ticked.
- [ ] Workflow reviewed by Paweł; every finding fixed or explicitly accepted.
- [ ] Branch protection enabled with Paweł's approval.
- [ ] Merged to `main` from `feature/add-ci`, with a green `CI` run on the merge commit.
