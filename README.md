# PayLink API

## Tech Stack
- **Language:** Java 21.0.13 LTS
- **Framework:** Spring Boot 4.2.0
- **Build Tool:** Maven (`mvnw.cmd` / `./mvnw`)

## Running Tests
From `src/paylink-api`:
```cmd
mvnw.cmd test
```

## Health Check
- `GET /health` -> `200 OK` with `{"status":"UP"}`
