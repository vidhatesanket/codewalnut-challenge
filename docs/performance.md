# Search performance record

## Current implementation and index rationale

The API normalizes `q` with `Locale.ROOT` and applies an anchored lexical interval on the pre-normalized `nameKey` field, not a regular expression. The interval is `nameKey >= q` and `nameKey < successor(q)`; the implementation carries across maximum Unicode scalar values and uses simple collation. `active=true` is always present, category is an exact optional equality, results sort by `nameKey,_id`, MongoDB applies `skip/limit`, and a separate count query provides the exact pre-pagination total.

Indexes are created whether or not seed inserts are enabled:

- `{ active: 1, nameKey: 1, _id: 1 }` supports broad active prefix scans and the requested deterministic order.
- `{ active: 1, category: 1, nameKey: 1, _id: 1 }` supports a category equality followed by prefix traversal and the same order.

Both indexes and query operations specify simple collation so comparison and sort semantics agree. Confirm the planner's chosen indexes on the actual local MongoDB version using `scripts/explain.js`. The script reports `executionStats`, including `nReturned`, `totalKeysExamined`, and `totalDocsExamined`, for broad, category, and prefix+category page/count plans. A plan must be checked rather than assumed: exact count may use a different winning plan than the page query.

## Benchmark procedure

1. Start MongoDB and the API with the clean fixture seed enabled; wait for initialization and confirm `db.products.countDocuments({})` is `50007`.
2. Record OS, CPU, logical processors, and memory printed by `scripts/benchmark.ps1`; also record MongoDB server version and whether Mongo ran in Docker.
3. Run `mongosh "mongodb://localhost:27017/searchhub_catalog" scripts/explain.js` and record the winning index and execution statistics for the broad page and exact-count plans.
4. Run `./scripts/benchmark.ps1` in PowerShell. It performs five warmups then 60 sequential calls to the broad query (`q` empty, no category, page 0, size 20), reporting nearest-rank p50/p95 and max latency. These are HTTP round-trip times and include API, MongoDB, and local process/network overhead.
5. Keep machine, seed, API/JVM options, MongoDB version, query, warmups, and run count unchanged when comparing revisions. Do not mix records made with different seed contents.

## Evidence record

| Revision | Hardware / OS | MongoDB | Documents | Runs (warmup + measured) | p50 | p95 | max | Winning page/count plans and examined docs/keys |
|---|---|---|---:|---:|---:|---:|---:|---|
| Initial workspace implementation | Not measured: API could not be built or started in the available environment (Maven is not installed) | Not run | Not verified | 5 + 60 is the script default, not an observed run | — | — | — | Not collected |

No latency or query-plan result is claimed here. The performance target of warmed p95 <= 200 ms remains unverified. Run the procedure above on the intended local stack and append the observed values; do not treat this documentation or the target as measurement evidence.

## Trade-offs and follow-up

- Exact totals require an additional count operation on every search. This is intentionally retained to satisfy the API contract; measure count and page plans separately. If count dominates after measurement, possible future product decisions include a cached/approximate total or a no-total cursor API, neither of which is contract-compatible as implemented.
- Skip pagination is bounded by the contract's maximum page 1000 and size 100. Deep pages still scan/advance index entries; range/seek pagination could improve that but would change the page-number API and is not required for this lab.
- The broad query necessarily counts all active matches, but the page response remains bounded to at most 100 records. No full catalog is materialized in Java or sent to the browser.
- The fixture seeder inserts deterministic 50,000 generated rows plus seven named fixtures only when the products collection is empty. It does not repair partially seeded collections; reset the local Compose volume for a clean deterministic reseed.
