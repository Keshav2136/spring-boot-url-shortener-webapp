# URL Shortener API (Java / Spring Boot)

Small Spring Boot 3.3.5 / Java 21 REST API that shortens URLs.

## Run
```sh
mvn spring-boot:run        # http://localhost:8083
mvn test
```

## Endpoints
- `GET /healthz`
- `POST /api/links` `{"url":"https://example.com/long","alias":"my-link","expiresInDays":30}` (alias/expiry optional) -> 201
- `GET /{code}` -> 302 redirect to target, counts the click
- `GET /api/links` list, `GET /api/links/{code}/stats`, `DELETE /api/links/{code}`

Codes are base62 from a sequence; custom aliases are 3-32 chars of `A-Za-z0-9_-`,
conflicts return 409. Only http/https URLs are accepted.

## Honest limits
Starter-grade: in-memory storage (links lost on restart), single instance,
no auth/rate-limiting, no persistence or analytics beyond a click counter.
Not production.
