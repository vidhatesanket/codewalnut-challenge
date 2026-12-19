# SearchHub Catalog

A local full-stack catalog-search lab: Spring Boot/MongoDB API, React/Vite/Bootstrap UI, deterministic 50,007-product seed, JWT authentication, server-side pagination, and optional Playwright acceptance tests.

## Requirements

- Java 17+ (the API includes a Maven launcher; Maven does not need to be installed globally)
- Node.js 20+
- Docker with Compose (or a local MongoDB 7 instance)

## Run locally --

1. Start MongoDB: `docker compose up -d mongo`
2. In `api`, run `mvnw.cmd spring-boot:run` from Command Prompt (or `./mvnw.cmd spring-boot:run` from PowerShell). The project-local launcher downloads Maven 3.9.9 to your user profile on first use; a global Maven install is not required.
3. In `web`, run `npm install` once, then `npm run dev`.
4. Open the Vite URL printed in the terminal. The dev server proxies `/api` to `http://localhost:8080`.

Local training accounts: `viewer` / `ViewerDemo123!`; `admin` / `AdminDemo123!`. These are fixture credentials only. The development JWT secret is also local-only and must be replaced for any non-lab deployment.

The API and UI can be run independently. Set `MONGODB_URI`, `JWT_SECRET`, and `SERVER_PORT` for the API as needed. API contract: `POST /api/auth/login`, `GET /api/products/search`, and admin-only `PATCH /api/products/{id}/visibility`.

## Checks

- API: `cd api && mvnw.cmd test` (Command Prompt) or `./mvnw.cmd test` (PowerShell)
- UI unit tests: `cd web && npm test`
- Browser tests: start MongoDB and API, then run `cd web && npm run test:e2e` (Playwright installs its browser separately on first setup).

The API seeds the catalog only when the `products` collection is empty. It creates active/nameKey/_id and active/category/nameKey/_id indexes. Search uses literal lexical prefix bounds, Mongo filtering/sorting/skip/limit, plus an exact count. See `docs/performance.md` for the benchmark procedure and trade-offs.
