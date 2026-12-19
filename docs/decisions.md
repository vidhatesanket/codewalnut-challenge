# Decisions and verification notes

## Acceptance-first plan

The implementation prioritized: (1) server-derived authorization and stateless signed tokens; (2) active-only literal prefix/category search with deterministic database pagination and exact totals; (3) hide/unhide with the admin role enforced by the API; (4) debounced, stale-safe UI requests; then (5) repeatable tests and diagnostics. The workspace began empty, so this is a clean implementation rather than a repair of an existing baseline.

## Material decisions

- **Range prefix versus regex:** An independent review suggested escaped anchored regex as an alternative and called out Unicode/collation edge cases. I kept lexical range bounds instead: user input is never interpolated into a regex, special characters remain literal, and both query and indexes use simple collation. The bound increments Unicode code points and carries across a maximum trailing code point; unit tests cover that helper. This still requires the nameKey values to be seeded normalized as specified.
- **No client-side authorization:** The server issues the role from the stored user and enforces `VIEWER`/`ADMIN` on each route. The UI only conditionally renders the admin action as a usability feature. Hiding a control is not treated as authorization.
- **Memory-only session:** The bearer token lives in React state only, not local/session storage. Sign-out and a 401 invalidate pending request generations and clear the session.
- **Separate exact count:** Count and page retrieval are explicit Mongo operations. This honors exact totals, though concurrent visibility updates can occur between the two operations; no distributed transaction is introduced.
- **Seeding and indexes:** Product indexes initialize even when demo fixture insertion is disabled. A clean products collection receives deterministic fixtures; a partially populated collection is intentionally not destructively rewritten.
- **Scope:** No gateway, external identity provider, cloud setup, refresh token, or extra service infrastructure. Compose provides only local MongoDB.

## Verification evidence / limits

- Frontend `npm install` completed. `npm run build` passed (TypeScript check and Vite production build). `npm test` passed: 2 Vitest tests.
- Java/Maven verification could not run because `mvn` is not installed in the environment. The API unit and Testcontainers integration tests are present but **not run**.
- Playwright journeys are authored but **not run**; they require the API, seeded MongoDB, and an installed browser. The browser test afterEach restores the mutated named fixture.
- No valid before/after repair comparison is available: the workspace was empty and supplied no baseline application. Comparing a nonexistent/broken baseline with this correct implementation would not be an equivalent-output performance comparison.
- No benchmark was run and no latency or query-plan numbers are fabricated. See [performance.md](performance.md) for reproducible steps and the unmeasured result record.

## Production-only considerations (not implemented)

Replace the local JWT secret with a managed, rotated secret; disable fixture seeding and credentials; use TLS and authenticated MongoDB; consider login rate limiting and operational monitoring. These are deployment concerns outside this local lab.
