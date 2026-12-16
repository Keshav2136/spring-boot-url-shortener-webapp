# URL Shortener (Web + API)

Small Spring Boot 3.3.5 / Java 21 REST API that shortens URLs.

## Run
```sh
mvn spring-boot:run        # http://localhost:8083
mvn test
```

## Web UI
Thymeleaf dashboard at `GET /`: shorten-a-URL form (optional custom
alias and expiry), link table with click counts and expiry, delete
buttons; short links still redirect via `GET /{code}`. It uses the
same `LinkService` as the REST API. Run
`mvn spring-boot:run`, then open http://localhost:8083/ in a browser.
Like the API, the web UI has no auth by default; links live in
in-memory H2 unless the Postgres profile is on (see below).

## Endpoints
- `GET /healthz`
- `POST /api/links` `{"url":"https://example.com/long","alias":"my-link","expiresInDays":30}` (alias/expiry optional) -> 201
- `GET /{code}` -> 302 redirect to target, counts the click
- `GET /api/links` list, `GET /api/links/{code}/stats`, `DELETE /api/links/{code}`

Codes are base62 from a sequence; custom aliases are 3-32 chars of `A-Za-z0-9_-`,
conflicts return 409. Only http/https URLs are accepted.

## Honest limits
Starter-grade: single instance, no per-user auth/rate-limiting by
default (optional API key below), no analytics beyond a click
counter, schema managed by Hibernate `ddl-auto=update` instead of
migrations. Default H2 links are lost on restart; use the Postgres
profile for persistence. Not production.

## PostgreSQL / Supabase (optional)

Default run and `mvn test` need no database server: JPA uses in-memory
H2 (`jdbc:h2:mem:url_shortener`), so links and click counts vanish on restart. For persistence,
activate the `postgres` profile (`application-postgres.properties`),
which reads `SPRING_DATASOURCE_URL` / `SPRING_DATASOURCE_USERNAME` /
`SPRING_DATASOURCE_PASSWORD` from the environment. Schema is created/
updated by Hibernate (`JPA_DDL_AUTO=update` by default); use Flyway or
Liquibase migrations before calling this production.

Local Postgres via Docker:

```sh
docker compose up -d postgres          # postgres:16 on localhost:15434
SPRING_PROFILES_ACTIVE=postgres \
SPRING_DATASOURCE_URL=jdbc:postgresql://localhost:15434/url_shortener \
SPRING_DATASOURCE_USERNAME=app SPRING_DATASOURCE_PASSWORD=app \
  mvn spring-boot:run                  # http://localhost:8083
```

(`app`/`app` are throwaway local-dev credentials from
`docker-compose.yml`, overridable via `POSTGRES_USER`/`POSTGRES_PASSWORD`;
see `.env.example`. Spring Boot does not load `.env` files by itself,
so export the variables or set them on your host.)

Supabase is just hosted PostgreSQL, so the same profile works; only
the connection string changes. Supabase dashboards hand out a
`DATABASE_URL` like
`postgresql://postgres.<project-ref>:<password>@aws-0-<region>.pooler.supabase.com:6543/postgres`.
This app does not parse `DATABASE_URL` directly: convert it to JDBC by
moving credentials into the username/password variables:

```sh
SPRING_PROFILES_ACTIVE=postgres \
SPRING_DATASOURCE_URL='jdbc:postgresql://aws-0-<region>.pooler.supabase.com:6543/postgres?sslmode=require&prepareThreshold=0' \
SPRING_DATASOURCE_USERNAME='postgres.<project-ref>' \
SPRING_DATASOURCE_PASSWORD='<database password from the Supabase dashboard>' \
  mvn spring-boot:run
```

Pooler notes: port 6543 is PgBouncer in transaction mode, hence
`prepareThreshold=0` (server-side prepared statements do not survive
transaction pooling) and `sslmode=require`. For the first run / schema
changes, the session pooler or direct connection
(`db.<project-ref>.supabase.co:5432`, username `postgres`) is the
safer choice; direct connections may require IPv6 or Supabase's IPv4
add-on depending on plan. A direct database connection is a trusted
backend credential and bypasses Supabase Row Level Security, so keep
it server-side only, never in a frontend or in git, and rotate it if
it ever leaks.

Generated base62 codes skip codes already in the database, so a
restart against Postgres cannot reissue a live code. Click increments
are synchronized in-process; multi-instance deployments should switch
to an atomic `UPDATE links SET clicks = clicks + 1 WHERE code = ?`.

## Optional API-key auth / JWT

Auth is off by default. Set `API_KEY` in the environment and every
`/api/**` request must then send header `X-API-Key: <value>`
(constant-time comparison in `ApiKeyAuthFilter`; missing/wrong key
gets `401`). Unset/blank `API_KEY` disables the check, which is how
local runs and tests work with no secret in the repo. Scope is honest:
`/healthz`, the Thymeleaf dashboard and any public redirect routes are
not covered (a browser cannot attach the header), so do not expose
the dashboard publicly without real auth in front of it.

JWT is not implemented here; an API key identifies a caller, not a
user. To add user auth, add
`spring-boot-starter-oauth2-resource-server`, set
`spring.security.oauth2.resourceserver.jwt.issuer-uri` from the
environment (for Supabase Auth:
`https://<project-ref>.supabase.co/auth/v1`, which publishes JWKS for
signature validation), require a valid `Authorization: Bearer <jwt>`
on `/api/**`, and authorize on its claims (`sub`, `aud`, `exp`, role).
Never validate tokens with the Supabase `service_role` key in app
code, and never ship that key to a client.
