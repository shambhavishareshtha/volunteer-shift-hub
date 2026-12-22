# Volunteer Shift Hub

Volunteer Shift Hub is a Spring Boot REST API for publishing community events, filling volunteer shifts, tracking sign-up history, and notifying volunteers when a shift is cancelled. Swagger UI and Postman are the demonstration clients.

| Student detail | Value |
| --- | --- |
| Roll number | 25BCS10183 |
| Student name | Shambhavi Shareshtha |
| SST email | shambhavi.25bcs10183@sst.scaler.com |
| Submission repository | [shambhavishareshtha/volunteer-shift-hub](https://github.com/shambhavishareshtha/volunteer-shift-hub) |

## Versions

| Component | Version |
| --- | --- |
| Java | Temurin JDK 17.0.17+10 used in development, CI and container build |
| Maven / Maven Wrapper | 3.9.9 / 3.3.4, with a pinned distribution and SHA-256 |
| Spring Boot / Spring Framework | 3.5.16 / 6.2.19 |
| Spring Security / Hibernate | 6.5.11 / 6.6.53.Final |
| Flyway / PostgreSQL JDBC | 11.7.2 / 42.7.11 |
| PostgreSQL | 17.12, `postgres:17.12-bookworm` in Compose and Testcontainers |
| Testcontainers / springdoc-openapi | 1.21.4 / 2.10.2 |
| Docker / Compose | Docker Desktop Linux Engine 29.10.2 / Compose v5.8.1 used for deployment verification |
| Newman | 6.2.1 for optional command-line collection execution |

Spring Boot manages the framework, migrations, database driver and Testcontainers versions. Springdoc 2.10.2 is pinned separately and supports Spring Boot 3.5. Spring Boot 3.5.16 supports Java 17 and Maven 3.6.3 or later. [Spring Boot system requirements](https://docs.spring.io/spring-boot/3.5/system-requirements.html) · [Managed dependency versions](https://docs.spring.io/spring-boot/3.5/appendix/dependency-versions/coordinates.html) · [Springdoc compatibility matrix](https://springdoc.org/v2/#what-is-the-compatibility-matrix-of-springdoc-openapi-with-spring-boot) · [Maven Wrapper](https://maven.apache.org/tools/wrapper/)

## Set up on Windows

Run the commands from the project root with JDK 17 on PATH or `JAVA_HOME` pointing to its installation.

```powershell
java -version
.\mvnw.cmd --version

# Create local credentials once. Keep the existing .env on subsequent runs.
if (-not (Test-Path -LiteralPath .env)) {
    $databaseBytes = New-Object byte[] 32
    $signingBytes = New-Object byte[] 32
    $random = [Security.Cryptography.RandomNumberGenerator]::Create()
    try {
        $random.GetBytes($databaseBytes)
        $random.GetBytes($signingBytes)
    } finally {
        $random.Dispose()
    }
    @(
        'POSTGRES_DB=volunteer_shift_hub'
        'POSTGRES_USER=volunteer_shift_hub'
        "POSTGRES_PASSWORD=$([Convert]::ToBase64String($databaseBytes))"
        "VSH_JWT_SECRET=$([Convert]::ToBase64String($signingBytes))"
        'VSH_CORS_ORIGINS='
        'VSH_DEMO_ENABLED=false'
    ) | Set-Content -LiteralPath .env -Encoding ASCII
}
```

On Unix, make sure `unzip` is on PATH so the wrapper can use the Maven ZIP archive covered by the pinned checksum. If `.env` does not yet exist, create it with `umask 077`, using the variable names in [.env.example](.env.example) and separate results from `openssl rand -base64 32` for `POSTGRES_PASSWORD` and `VSH_JWT_SECRET`. Run `sh ./mvnw --version`. Keep the signing key stable across restarts. Changing it invalidates existing tokens.

### Run the application and database with Docker Compose

```powershell
docker compose config --quiet
docker compose up --build -d
docker compose ps
Invoke-RestMethod http://localhost:8080/actuator/health
```

Stop with `docker compose down`. The named database and avatar volumes survive a normal shutdown. Host ports default to loopback 5432 and 8080 and can be changed with `VSH_DB_PORT` and `VSH_APP_PORT` in `.env`.

### Run with Maven and PostgreSQL

Start only PostgreSQL with `docker compose up -d db`, or provision an empty database and application role on a native PostgreSQL 17.12 instance. For a local PostgreSQL installation with the CLI on PATH, use `createuser --username=postgres --pwprompt volunteer_shift_hub` and `createdb --username=postgres --owner=volunteer_shift_hub volunteer_shift_hub`. Enter your chosen role password when prompted.

For the `.env` generated above, set the process environment and run Maven:

```powershell
$settings = Get-Content -LiteralPath .env -Raw | ConvertFrom-StringData
$dbPort = if ($settings.VSH_DB_PORT) { $settings.VSH_DB_PORT } else { '5432' }
$env:VSH_DB_URL = "jdbc:postgresql://localhost:${dbPort}/$($settings.POSTGRES_DB)"
$env:VSH_DB_USER = $settings.POSTGRES_USER
$env:VSH_DB_PASSWORD = $settings.POSTGRES_PASSWORD
$env:VSH_JWT_SECRET = $settings.VSH_JWT_SECRET
$env:VSH_CORS_ORIGINS = $settings.VSH_CORS_ORIGINS
$env:VSH_DEMO_ENABLED = $settings.VSH_DEMO_ENABLED
.\mvnw.cmd spring-boot:run
```

Use your actual host, port, database and role password for a native PostgreSQL installation. A packaged run uses `java -jar target/volunteer-shift-hub-1.0.0.jar` in the same environment. On Unix export the matching variables, then run `sh ./mvnw spring-boot:run`.

| Setting | Effect |
| --- | --- |
| `VSH_DB_URL`, `VSH_DB_USER`, `VSH_DB_PASSWORD` | PostgreSQL connection. Password is required. |
| `VSH_JWT_SECRET` | Required base64 signing key, at least 32 random bytes before encoding |
| `VSH_JWT_ISSUER`, `VSH_JWT_AUDIENCE`, `VSH_JWT_LIFETIME` | Defaults `volunteer-shift-hub`, `volunteer-shift-hub-api`, `30m` |
| `VSH_CORS_ORIGINS` | Comma-separated explicit HTTP(S) origins, empty by default |
| `VSH_UPLOAD_ROOT` | File storage directory, defaults to `uploads` |
| `VSH_AVATAR_MAX_BYTES` | Default 5,242,880 bytes for the input file and re-encoded image |
| `VSH_MULTIPART_MAX_REQUEST_BYTES` | Default 6,291,456 bytes. Keep above the file limit to accommodate multipart headers. |
| `VSH_DEMO_ENABLED` | Defaults to false. Set to true only for an isolated course demo. |
| `SPRING_PROFILES_ACTIVE=dev` | Optional Hibernate SQL statement logging. Parameter values remain disabled. |

## Test and demonstrate

```powershell
.\mvnw.cmd test
.\mvnw.cmd clean verify
```

Use `sh ./mvnw test` and `sh ./mvnw clean verify` on Unix. The default full build starts a real PostgreSQL container through Testcontainers, so Docker must be running. Without Docker, the integration suite can use a deliberately configured, disposable loopback PostgreSQL 17.12 instance with a role that can create schemas in its `postgres` database. Set `VSH_TEST_POSTGRES_PORT`, `VSH_TEST_POSTGRES_USER` and `VSH_TEST_POSTGRES_PASSWORD` before `clean verify`. Each test run creates a randomized schema and a temporary upload directory. Use a dedicated cluster, since the loopback mode leaves the test schemas there.

- Swagger UI at [localhost:8080/swagger-ui.html](http://localhost:8080/swagger-ui.html). Login through `/api/auth/login` and paste the returned access token into **Authorize**.
- OpenAPI JSON at [localhost:8080/v3/api-docs](http://localhost:8080/v3/api-docs).
- Actuator health at [localhost:8080/actuator/health](http://localhost:8080/actuator/health).
- Import the [Postman collection](postman/Volunteer%20Shift%20Hub.postman_collection.json) and [environment template](postman/Volunteer%20Shift%20Hub.postman_environment.json), then run **Main workflow**. Select a local JPEG or PNG for the separate avatar folder.
- Run `powershell -NoProfile -File .\scripts\demo.ps1` for the cancellation and final-place demonstrations. The script registers fictional accounts with unique identifiers. Its writes remain in the chosen database.

To seed fictional fixtures on startup, set `VSH_DEMO_ENABLED=true` in the Maven process or Compose `.env`, then start the application. The seed creates two organizers, three volunteers, a private draft, a published event, a two-place cleanup and another two-place shift with one place prefilled. Log in with `demo.organizer@example.test`, `demo.other-organizer@example.test`, or `demo.volunteer1@example.test` through `demo.volunteer3@example.test`. The shared development-only password is `DevOnly-Volunteer-2026`. The seed runs once per database and keeps its original dates. The script or Postman can create fresh scenarios later.

### Check persistence across restart

1. Create a fictional organizer, profile, event, shift and avatar through Postman. Save the profile and shift IDs, credentials, and avatar URL.
2. For Compose, run `docker compose down` and `docker compose up -d` with the same `.env` and project name. For native PostgreSQL and Maven, restart the app and the same PostgreSQL instance with its existing data directory.
3. Log in again. Read the same IDs, fetch `/api/accounts/me/avatar`, and compare the saved fields. The database retains the original creation times and Flyway migration history. The avatar requires the original upload directory or volume.

## API and permission overview

Authenticated accounts can read organizer profiles and discover published events and eligible shifts. Organizers create and maintain resources they own and manage their own rosters. Volunteers manage their own sign-ups. Each user has their own notifications and avatar. Draft events and their shifts are visible only to the owning organizer. A former or current participant can read their published shift by ID after it leaves discovery.

Lab 02 routes return ordinary lists with `[]` when empty. PUT requires the complete editable state. PATCH changes supplied fields, rejects explicit null and protected or unknown properties, and validates the merged state. A supplied tag array replaces the old array, and an empty array clears it. Authenticated role failures return 403, while invalid or missing authentication returns 401. See the [API reference](docs/api.md) for all rules and examples.

## Known limitations

- A file-system crash can leave unreferenced avatar files. The application removes superseded files after commit and cleans new files on known rollbacks. One shared durable upload directory is required if several app processes use the same database.
- JWTs expire without a refresh or server-side revocation flow. The demo API assumes local use. Use HTTPS if deployed outside loopback, and keep demo data disabled.
- Lab collection endpoints are unpaged as required. Discovery and history are paged. Available places can change after a read.
- A shift already seeded into a database keeps its original date. Re-run the demo script for fresh future shifts.

## Submission checklist

- [x] Record your name, SST email and roll number.
- [ ] Run `clean verify` with Docker enabled and keep the unit and integration reports.
- [ ] Record the submitted commit SHA and its matching [GitHub Actions run](https://github.com/shambhavishareshtha/volunteer-shift-hub/actions/workflows/ci.yml).
- [ ] Confirm assignment-specific submission fields and any required screenshots or PR evidence. The repository is public for review.
- [ ] Submit the required form or repository link yourself.

[Requirements and syllabus matrix](docs/requirements-matrix.md) · [Architecture](docs/architecture.md) · [Viva guide](docs/viva-guide.md) · [Demo script](docs/demo-script.md) · [Verification record](docs/verification.md) · [Independent audit](docs/independent-audit.md)
