# Volunteer Shift Hub independent audit

**Verdict: PASS for local verification.** The full Testcontainers suite, Docker image build, isolated Compose workflow, and restart persistence passed on Docker Desktop. The earlier native PostgreSQL and packaged-JAR evidence is retained below. Remote results are recorded separately by commit in the [GitHub Actions workflow](https://github.com/shambhavishareshtha/volunteer-shift-hub/actions/workflows/ci.yml).

The acceptance criteria were the original Lab 02 and final-project brief and the 20-session syllabus. The audit used a fresh password-protected cluster on loopback port 55474, per-run integration schemas and temporary upload directories, and a separate packaged-app smoke schema on port 58084. The initial audit predated Git initialization, so those local results have no commit SHA. No applicable `AGENTS.md` was found in the workspace or its ancestors. The audit preserved normal database and volume state and used a scratch directory for the README's `.env` commands.

In the tables, **PASS** identifies an observed local result or a source check with its scope stated. **FAIL** identifies a defect seen before correction. **BLOCKED** identifies a requirement whose execution or external evidence remains unavailable.

## Defects and regression evidence

| Before | Finding | Correction | After |
| --- | --- | --- | --- |
| FAIL | Live `/v3/api-docs` showed empty request models for both Lab PATCH operations. The API accepted fields that Swagger did not describe. | Expose the explicit editable fields with `@JsonProperty` in `OrganizerProfilePatchRequest` and `VolunteerShiftPatchRequest`. Retain `@JsonSetter(nulls = FAIL)`. | PASS. `AuditGapsIT.swaggerDescribesOnlyTheOptionalLabPatchFields` verifies all ten optional fields across the two models and a working Swagger UI. `Lab02IT` rechecks omissions, nulls and protected fields. |
| FAIL | An authenticated avatar request using multipart form data without a boundary returned 500. | `ApiErrorHandler.handleMultipart` handles identifiable malformed content types and missing boundaries as invalid input. Unexpected multipart failures still take the internal-error path. | PASS. `AuditGapsIT` reproduces the original request and checks 400, `INVALID_INPUT`, correlation ID and absence of avatar metadata. A 5 MiB + 1 byte file still returns 413. |
| FAIL | The Windows Maven setup hard-coded port 5432 after documenting the Compose host-port override. | The README reads `VSH_DB_PORT`, defaulting to 5432. | PASS. Ran the README's environment and setup snippets in a scratch directory. A second setup preserved its `.env`, and setting port 55474 produced the expected JDBC URL. |
| FAIL | The original race tests did use separate PostgreSQL connections, but their service calls joined test-created transactions. That could conceal a missing service transaction in production. Concurrent organizer cancellation also lacked a dedicated test. | `ConcurrencyIT` now makes real authenticated HTTP calls and observes two distinct backends in the coordinator's PostgreSQL blocking graph before releasing the lock. Added concurrent organizer cancellation. | PASS. All six concurrency and rollback tests passed. Application transactions own their commit boundaries. |
| FAIL | The Linux Docker builder lacked `unzip`. The Maven Wrapper switched to a tarball while checking the pinned ZIP checksum, so the build stopped. | Install `unzip` in the Docker build stage and document the Unix wrapper prerequisite. | PASS. A fresh `build --no-cache app` completed with the original pinned ZIP checksum. [Apache Maven Wrapper launcher](https://raw.githubusercontent.com/apache/maven-wrapper/maven-wrapper-3.3.4/maven-wrapper-distribution/src/resources/only-mvnw) |

## Lab 02 contracts

Java paths in the tables are relative to `src/main/java/edu/sst/volunteershifthub`. Test classes are under the matching test package.

| Requirement | Status | Implementation and independent evidence |
| --- | --- | --- |
| Exact package and entry point | PASS | `VolunteerShiftHubApplication` is in `edu.sst.volunteershifthub`. Confirmed source declaration and launched the packaged JAR on Java 17. |
| Required organizer entity, controller, service and repository | PASS | Inspected `entity/OrganizerProfile`, `controller/OrganizerProfileController`, `service/OrganizerProfileService`, and `repository/OrganizerProfileRepository`. Actual database rows survived restart. |
| Organizer routes and delegation | PASS | Under `/api/profiles`, POST calls `create`, GET calls `findAll`, GET `/{id}` calls `findById`, PUT calls `replace`, PATCH calls `patch`, and GET `/search` calls `searchByTag`. Inspected each annotation and its corresponding service invocation. Exercised all six in `Lab02IT` and Newman. |
| Required shift entity, controller, service and repository | PASS | Inspected `entity/VolunteerShift`, `controller/VolunteerShiftController`, `service/VolunteerShiftService`, and `repository/VolunteerShiftRepository`. The restarted JAR returned the same shift record. |
| Shift routes and delegation | PASS | Under `/api/listings`, POST calls `create`, GET calls `findAll`, GET `/{id}` calls `findById`, PUT calls `replace`, PATCH calls `patch`, GET `/search` calls `searchByTag`, and GET `/by-owner/{ownerId}` calls `findByOwnerId`. Source inspection and authenticated `Lab02IT` calls covered all seven. |
| Exact Java service return types | PASS | Both `create`, `findById`, `replace` and `patch` return their module's Response DTO. `findAll`, `searchByTag` and shift `findByOwnerId` return `List<OrganizerProfileResponse>` or `List<VolunteerShiftResponse>` as applicable. Inspected declarations, confirmed the generic signatures from compiled classes with `javap -classpath target/classes`, and checked JSON array responses. Separate discovery routes use `PageResponse`. |
| Eight distinct DTOs used | PASS | Each module's `CreateRequest`, `ReplaceRequest`, `PatchRequest` and `Response` is a separate source type in `dto`. Controllers bind the three corresponding input types and services explicitly map output. Rechecked generated PATCH schemas. |
| Repository interfaces and exact methods | PASS | Both extend `JpaRepository<RequiredEntity, Long>`. Profile has `findByEmailIgnoreCase` and `findDistinctByTag`. Shift has `findDistinctByTag` and `findByOwner_Id` with account/time parameters for visibility. Inspected bound JPQL and exercised queries against real PostgreSQL. |
| Whole, case-insensitive tags and no duplicates | PASS | `Input.tags` normalizes tags, repository membership tests compare the whole tag, and tag tables use composite primary keys. Lab tests checked case variants, near matches and deduplication. |
| Status and empty result contracts | PASS | `Lab02IT` verified 201 creation, 200 reads and edits, 400 invalid input, 404 missing resources and 409 duplicate contact email including case variants. An independent baseline probe verified that both fresh collection routes returned exactly `[]`. |
| Owner existence and empty visible listings | PASS | `VolunteerShiftService.findByOwnerId` checks profile existence before the visibility query. Lab tests covered missing and existing empty owners. The independent HTTP flow checked a real owner whose draft shift yielded `[]` to a volunteer. |
| PUT and merged PATCH behavior | PASS | Bean Validation requires complete editable PUT state. PATCH keeps omitted fields, rejects explicit null, and checks merged start/end and capacity. Lab tests cover invalid and valid requests. An empty tag array clears tags and a supplied array replaces them. |
| Generated and protected fields | PASS | V1 identity keys, immutable JPA ownership fields, and unknown JSON field rejection. Tests checked protected IDs, timestamps, owner fields, shift status and event ID plus retained creation time. |
| DTO-only output and authenticated access | PASS | `OrganizerProfileService.response` and `VolunteerShiftService.response` map plain DTOs. Lab and independent HTTP checks inspected payloads and confirmed that authentication remains enabled. |

## Final-project requirements

| Requirement | Status | Implementation and evidence |
| --- | --- | --- |
| Supported Java, Maven, Boot and starter stack | PASS | Windows and POSIX-script wrappers returned Maven 3.9.9 on Temurin 17.0.17+10. `pom.xml` uses Boot 3.5.16, managed dependencies, and springdoc 2.10.2. Verified release-17 compilation, executable JAR, Spring MVC with Jakarta validation and real JPA queries. [Boot compatibility](https://docs.spring.io/spring-boot/3.5/system-requirements.html) · [Springdoc matrix](https://springdoc.org/v2/#what-is-the-compatibility-matrix-of-springdoc-openapi-with-spring-boot) |
| Domain mappings and database integrity | PASS | Account, organizer profile, event, shift, signup, notification and avatar all have real JPA relationships and FK-backed persistence. V1–V3 applied to new schemas with Hibernate validation. `Lab02IT` checked time/capacity constraints and `AuditGapsIT` verified PostgreSQL rejected an event/shift owner mismatch. |
| Passwords, accounts and roles | PASS | `AuthService` uses BCrypt with normalized email uniqueness. `WorkflowIT.authenticationChecksCredentialsClaimsExpiryAndCors` verified credentials, duplicate email and rejection of an invalid role. Current-account response, routes and DTOs expose no role update path. The login response intentionally returns the access token to the caller. |
| Stateless JWT validation | PASS | `SecurityConfiguration` uses Spring resource-server processing and Nimbus with HS256, issuer, audience, expiry, positive subject and allowed roles. `WorkflowIT` checked missing, invalid, expired, independently signed, wrong-issuer and wrong-audience credentials. |
| Role and request ownership | PASS | Filter-level role matchers and service-level owner checks gate profile/event/shift edits and roster. `WorkflowIT`, `Lab02IT`, Newman, and independent HTTP covered cross-account denials. Account and owner fields in inputs cannot override the validated caller. |
| Cross-user signup and notification privacy | PASS | `SignupService.mine/cancel` and `NotificationService.list/markRead` scope queries to the caller. `AuditGapsIT` supplied other users' IDs in requests and verified the caller's own view; the smoke flow verified cross-recipient 404. |
| Draft concealment and publication | PASS | `EventService.findById/publish` and `VolunteerShiftRepository` visibility rules. `WorkflowIT` covered direct IDs, plain listings, tag search, by-owner and discoveries. Independent HTTP verified 404 and empty draft results followed by live discovery after publish. |
| Shift lifecycle and controlled clock | PASS | `ShiftRules`, `VolunteerShiftService.update/cancel/complete`, and injected `Clock`. Tests verified positive capacity, strict time ordering, start and end boundaries, terminal rejection and completed/cancelled history. A shift can complete strictly after its end per the documented API policy. |
| Discovery, history, filters and pages | PASS | `PageResponse`, `Input.page/DiscoveryFilter`, and repository queries apply the per-route sort, ID tie-break, exact tags and inclusive/exclusive date cutoffs. `WorkflowIT` tested ties, page bounds, dates, full-shift visibility, upcoming/history and remaining capacity. |
| Signup, volunteer cancellation and rejoin | PASS | `SignupService.signup/cancel` locks the shift, checks publication, open/future status, duplicate and capacity, and retains cancelled records. `WorkflowIT` and Newman observed place release, repeat idempotence, duplicate/full conflicts and rejoin under a new ID. No overlap rule exists in the service or database. |
| Capacity and schedule edits with confirmed signups | PASS | `VolunteerShiftService.update` counts confirmed signups while holding the shift lock. `WorkflowIT` verified lower-capacity conflict, a permitted increase, and rejection of a schedule change with confirmed signups. |
| Transaction entry, locking and timeout | PASS | Public Spring-proxied methods in `SignupService` and `VolunteerShiftService` own write transactions. `VolunteerShiftRepository.lockById` uses pessimistic row locking. Signup, cancellation, edits and completion use the same shift-first order. `ConcurrencyIT` observed real lock waits and a 409 `RESOURCE_BUSY` for the five-second timeout. |
| A. Two volunteers, one free place | PASS | `ConcurrencyIT.twoDifferentVolunteersCompeteForExactlyOneRemainingPlace` observed two blocked PostgreSQL HTTP backends, one 201, one 409 `SHIFT_FULL`, and exactly two committed confirmed rows for a two-place shift. |
| B. Duplicate concurrent signup | PASS | `ConcurrencyIT.concurrentRequestsFromSameVolunteerCreateOnlyOneActiveSignup` observed one 201 and one 409 `DUPLICATE_SIGNUP`. A duplicate SQL insert failed the partial unique index `uq_signup_active`. |
| C. Signup races organizer cancellation | PASS | `ConcurrencyIT.signupRacingWithOrganizerCancellationCannotLeaveAnActiveSignup` accepts either valid serialized outcome. It checks the shift is cancelled, no confirmed signup remains and the affected records and notifications agree with the HTTP outcome. |
| D. Cancellation rollback on persistence failure | PASS | `ConcurrencyIT.failureOnSecondNotificationRollsBackShiftSignupsAndFirstNotification` forces the second notification to fail. The API returns safe 500. SQL confirms the open shift, both confirmed signups, unchanged cancellation times and zero notifications. Retry commits all expected changes. |
| E. Concurrent and repeated organizer cancellation | PASS | `ConcurrencyIT.concurrentOrganizerCancellationNotifiesEachVolunteerExactlyOnce` queues two HTTP cancels, checks two 200 responses and one committed notification for each recipient and signup, then checks that a repeat creates no extra rows. |
| In-app inbox and idempotent read | PASS | `NotificationService` owns unread filtering and `lockOwned` protects the first read time. `WorkflowIT`, Newman and independent smoke verified unread counts, ownership and repeated reads. |
| Errors, safe logging, correlation, CORS and CSRF | PASS | `ApiErrorHandler`, `CorrelationFilter` and `SecurityConfiguration`. HTTP checks verified common envelopes, safe 500, 400 malformed multipart, 413 upload size, header/body ID agreement, allowlisted preflight and denial. Config uses stateless Authorization headers and documents the CSRF choice. Framework-rejected CORS preflights use the framework's response. |
| Avatar validation, confinement and consistency | PASS | `AvatarImage` decodes and re-encodes bounded JPEG/PNG. `LocalFileStorage` uses server UUID keys, rejects invalid keys and reads without following a file symlink. `AvatarService` locks its owning account and uses transaction completion for old/new file cleanup. `WorkflowIT` checked owner access, correct media, old bytes on rollback, removal and file counts. The audit checked size, bad framing and restart equality of exact bytes. Crash-orphan cleanup remains documented. |
| UTC and migration-backed persistence | PASS | `JsonConfiguration` validates an explicit offset and normalizes instants, PostgreSQL uses `timestamptz`, and Hibernate uses UTC with schema validation. Lab tests checked offset conversion and real constraints. Restart retained exact records, timestamps and avatar bytes. |
| Settings, dev profile, secrets and opt-in data | PASS | `AppProperties`, `application.yml`, `application-dev.yml`, `.env.example`, `.gitignore`, `DemoDataRunner` and V3. Scratch setup verified environment instructions. Independent smoke proved absent fixtures with opt-out, creation with opt-in, and idempotence on another restart. Runtime secrets and tokens stayed outside delivered files and sampled logs. |
| Observability and query design | PASS | Public limited health, MDC cleanup, safe error logging and `SignupMetrics.observe` after commit. `WorkflowIT` checked count and health behavior. Source inspection confirmed fetch graphs and batch fetching. Live dev-profile SQL showed the bound whole-tag predicate, ordered discovery SQL, and the grouped capacity query. This was a functional audit without a load benchmark. |
| OpenAPI, collection, environment and smoke script | PASS | The application served Swagger with bearer authorization and corrected PATCH schemas. The Postman v2.1 file matched the official JSON Schema; the environment had blank token slots. Newman exercised the main workflow. Avatar HTTP and restart tests cover the separate manual Postman avatar folder. |
| Automated suites and test isolation | PASS | Surefire and Failsafe in `pom.xml` ran 5 unit and 19 integration tests with zero failures, errors or skips in the final Testcontainers run. Randomized schemas and temporary avatars kept fixtures separate. |
| Packaged JAR | PASS | Boot JAR packaging and execution passed on Java 17. |
| Docker image build | PASS | Docker Desktop Linux built the corrected multi-stage Dockerfile from scratch. The local image is `vsh-deploy-dd6aa3bd-app` and runs as UID 10001. |
| Compose service runtime, networking and volumes | PASS | The isolated Compose deployment reached healthy application and database states. It passed authenticated HTTP and SQL checks. Recreating both containers retained the database and upload volumes, including exact avatar bytes. |
| Testcontainers-managed PostgreSQL startup | PASS | With every `VSH_TEST_POSTGRES_*` process override cleared, Testcontainers connected to Docker Desktop through the Windows named pipe, started `postgres:17.12-bookworm`, and Flyway migrated its randomized schema. The full suite executed on that container. |
| GitHub Actions local definition | PASS | `actionlint` passed. Inspected `.github/workflows/ci.yml` for JDK 17, Docker/Compose checks, complete `clean verify`, Docker build and commit-named artifacts. Local lint verifies the workflow definition. |
| GitHub Actions execution and submission | OUTSIDE LOCAL AUDIT | The [GitHub Actions workflow](https://github.com/shambhavishareshtha/volunteer-shift-hub/actions/workflows/ci.yml) records remote results by commit. Course submission is separate. |
| Delivery docs, student record and viva | PASS | Checked README, API reference, architecture, demo, verification, matrix, and 43-question viva guide against route/service source and changed test design. Roll number is `25BCS10183`. Name and SST email are marked for the student. |

## Syllabus coverage

| Session | Status | Verified or inspected evidence |
| --- | --- | --- |
| 1. HTTP, Boot, annotations and Git | PASS | Boot entry point, Maven and live JSON requests passed. Git submission evidence is pending. |
| 2. REST, binding, status and DTO CRUD | PASS | Both real Lab controller suites and Newman passed. |
| 3. Layers, DI, Optional and JUnit | PASS | Constructor injection, repository Optional lookups and Spring-managed service wiring inspected. Five fast JUnit tests passed. |
| 4. PostgreSQL, JPA and Flyway | PASS | Fresh Flyway schemas, Hibernate validation, committed rows and actual PostgreSQL restart in both native and Compose checks. |
| 5. Relationships, lazy loading and N+1 | PASS | JPA/FK and tag mappings checked. Fetch graphs, grouped queries and batch fetching inspected. `mappedBy` and cascades are explained in the architecture where applicable. |
| 6. Validation and errors | PASS | Malformed multipart framing, Bean Validation, protected fields, merged state and safe exception tests passed. |
| 7. Pagination, JPQL, SQL and OpenAPI | PASS | Date/tag/page tests, query bindings, count projection and generated OpenAPI inspected. Dev-only SQL statement logging is configured. |
| 8. Registration and password encoding | PASS | BCrypt role registration, duplicate email and real login verified. |
| 9. JWT claims, filter and principal | PASS | Real signer and resource-server tests plus rejection of bad signature, issuer, audience and expiry. |
| 10. Roles, ownership and status | PASS | Independent cross-owner and cross-volunteer HTTP denial tests. |
| 11. Applied membership workflow | PASS | Signup, duplicate prevention, capacity release and organizer decisions verified. |
| 12. ACID, isolation, locking and proxies | PASS | Real HTTP overlap, committed PostgreSQL assertions and failure-induced rollback. Propagation and optimistic alternatives are discussed in the viva guide. |
| 13. Lifecycle and consistency | PASS | Draft publication, terminal shifts, injected clock and cancellation checks. |
| 14. Nested routes and notifications | PASS | Signup/roster subresources and owned in-app inbox and read workflow. |
| 15. Multipart and storage | PASS | MIME is checked from decoded content, owner access and limits are verified, rollback and restart preserve bytes. |
| 16. Test levels and fixtures | PASS | Unit, random-port HTTP and PostgreSQL race fixtures all ran locally. The full Docker-backed run started PostgreSQL through Testcontainers and executed every test. |
| 17. Logs, MDC, Actuator and events | PASS | Correlation ID and health responses, SQL profile, safe log scan and after-commit metric assertion. |
| 18. Environment, profiles, CORS and CSRF | PASS | Scratch environment setup, CORS preflight, bearer design and persisted demo opt-in tested. |
| 19. Packaging, Docker and CI | PASS | Executable JAR, clean Docker build, Compose runtime, persistent volumes and local workflow lint passed. Remote Actions execution remains unverified. |
| 20. Complete engineering feature | PASS | Sign-up, lifecycle, transactions, tests and documentation verified locally. Git/PR/course evidence remains pending. |

DevConnect applications, memberships and invitations supplied workflow concepts. They map here to sign-ups, organizer ownership, lifecycle decisions and persisted notifications. The course-specific team and invitation features are outside the acceptance criteria.

## Commands, counts and evidence

Java 17.0.17+10 and Maven 3.9.9 ran the baseline and final checks. The following were run through the Windows wrapper, with an ignored workspace Maven cache and `-o -B -ntp '-Dmaven.repo.local=.verify-local/repository'`. For native runs, the audit also set `VSH_TEST_POSTGRES_PORT=55474`, `VSH_TEST_POSTGRES_USER=vsh_audit` and the disposable cluster password through its ignored file.

| Check | Command | Result |
| --- | --- | --- |
| Baseline | `.\mvnw.cmd test` and `.\mvnw.cmd clean verify` | Reproduced the original 5 unit and 14 PostgreSQL integration passes. |
| Focused regressions before the fix | `.\mvnw.cmd '-Dit.test=ConcurrencyIT,AuditGapsIT' verify` | 5 unit passed. 8 of 10 integration tests passed, with the two expected contract failures reproduced. |
| Focused regressions after the fix | `.\mvnw.cmd '-Dit.test=ConcurrencyIT,AuditGapsIT' verify` | 5 unit and 10 integration passed. |
| Final fast suite | `.\mvnw.cmd test` | 5 passed, zero failures, errors or skips. |
| Final complete suite | `.\mvnw.cmd clean verify` | 5 unit and 19 integration passed, zero failures, errors or skips. Failsafe includes 6 concurrency, 4 audit regression, 3 Lab and 6 workflow tests. |
| Earlier Docker discovery attempt | `.\mvnw.cmd '-Dit.test=Lab02IT' verify` with fallback variables cleared | This historical attempt stopped at Docker discovery before Docker Desktop became available. The full Testcontainers run below supersedes it. |
| Packaged runtime | `node .verify-local/independent-http-smoke.mjs` | Two organizers, three volunteers, public/draft routes, discovery, signups, capacity, unauthorized/authorized cancellation, history, inbox and read updates. Restart preserved exact profile/event/shift, signup, notification and avatar records and existing bearer access. |
| Existing viva demo | `powershell.exe -NoProfile -File .\scripts\demo.ps1 -BaseUrl http://127.0.0.1:58084` | The cancellation workflow passed. Separate final-place requests returned one 201 and one 409, with exactly two confirmed rows in the roster. |
| Newman | `npx.cmd --offline --yes --cache .verify-local/npm-cache --package=newman@6.2.1 --package=ajv-cli@5.0.0 newman run 'postman/Volunteer Shift Hub.postman_collection.json' -e 'postman/Volunteer Shift Hub.postman_environment.json' --folder 'Main workflow' --env-var 'baseUrl=http://127.0.0.1:58084'` | 58 requests, 79 assertions and zero failures. |
| Earlier Compose config | `.\.verify-local\docker-compose.exe --env-file .env.example config --quiet` and `.\.verify-local\docker-compose.exe ls` | Config valid. The daemon was unavailable during the original native audit. |
| Workflow validation | `.\.verify-local\actionlint\actionlint.exe .github/workflows/ci.yml` | Passed locally. |
| Git evidence | `git status --short --branch` and `git rev-parse HEAD` | No Git repository, hence no commit or tree comparison. |

The verified JAR is `target/volunteer-shift-hub-1.0.0.jar`. Its SHA-256 is `d6f15b2841f29afa5ff1909d9dda97b4d5bed451cbfa40e82e22276e54d389e7`.

Maven's current XML reports are under `target/surefire-reports` and `target/failsafe-reports`. The audit's native scripts and logs are in the ignored `.verify-local` folder. The validated source and test files are under `src`. No test annotations or default configuration quietly disabled the essential suites.

## Docker Desktop deployment follow-up

Docker info reported Engine **29.10.2**, **linux/x86_64**, and Docker Desktop in the `desktop-linux` context. The bundled Compose plugin reported **v5.8.1**. The Docker Desktop `resources\bin` directory was added to the verification process's PATH so the CLI and its credential helper could run. The first build attempt stopped at the missing helper. The next attempt revealed the Dockerfile's ZIP/tarball checksum mismatch, which the build-stage `unzip` installation fixed.

| Check | Command executed | Observed result |
| --- | --- | --- |
| Full Docker-backed Maven verification | `.\mvnw.cmd -o -B -ntp '-Dmaven.repo.local=.verify-local/repository' clean verify` on Java 17, with all `VSH_TEST_POSTGRES_*` process overrides cleared | **5 unit and 19 integration tests passed**, with zero failures, errors or skips. Failsafe ran AuditGapsIT (4), ConcurrencyIT (6), Lab02IT (3), and WorkflowIT (6). Testcontainers started PostgreSQL 17.12 and Flyway applied three migrations. |
| Image build | `docker --context desktop-linux compose --project-name vsh-deploy-dd6aa3bd --env-file .verify-local/vsh-deploy-dd6aa3bd/compose.env --file compose.yaml --progress plain build --no-cache app` | Local image `vsh-deploy-dd6aa3bd-app` built successfully. Linux/amd64 image ID `sha256:3c47011287c89c5620c49ecc39af7d94adea211b9042edde5f931528d69ae50f`. |
| Runtime and HTTP | `docker compose up --no-build -d --wait --wait-timeout 180` under the isolated project, driven by `node .verify-local/docker-deployment-smoke.mjs` | Both services healthy. The app reported `UP` on loopback port 53337, used PostgreSQL 17.12 on the Compose network, and ran as UID 10001. The DB's loopback port was 53338. Verified login, draft concealment, publish/discover, signups, full-shift rejection, cross-organizer denial, repeat cancellation, and notification ownership and read state. |
| Persistence | `docker compose down` and `docker compose up --no-build -d --wait --wait-timeout 180` with the same project and environment | Both container IDs changed. The same database and avatar volumes remained mounted. SQL counts and API records matched across recreation, existing JWT access and a fresh login worked, and the exact 69 avatar bytes matched. SHA-256 `ff1e8165d6240be8245f0c6dd6d2a259de32cbef844723c7489e96fa91503206`. |

The two project-specific volumes were `vsh-deploy-dd6aa3bd_postgres-data` and `vsh-deploy-dd6aa3bd_avatar-data`. The audit used generated credentials in an ignored environment file and loopback bindings. After verification the audit services were stopped and both volumes retained. Build, Testcontainers and HTTP logs are under `.verify-local/vsh-deploy-dd6aa3bd/`.

## Replay the isolated deployment

Docker Engine and its Compose plugin must be installed and running with Linux containers for the following. Use a fresh PowerShell session and choose free ports. The project name and ephemeral environment isolate this run from other Docker projects. [Compose project naming](https://docs.docker.com/compose/how-tos/project-name/)

```powershell
docker info
Get-ChildItem Env: | Where-Object Name -Like 'VSH_TEST_POSTGRES_*' | ForEach-Object {
    Remove-Item -LiteralPath ('Env:' + $_.Name)
}
.\mvnw.cmd clean verify

$project = 'vsh-audit-' + [Guid]::NewGuid().ToString('N').Substring(0, 8)
$env:VSH_DB_PORT = '55474'
$env:VSH_APP_PORT = '58084'
$env:VSH_DEMO_ENABLED = 'false'
$env:POSTGRES_PASSWORD = [Guid]::NewGuid().ToString('N')
$key = New-Object byte[] 32
$rng = [Security.Cryptography.RandomNumberGenerator]::Create()
try { $rng.GetBytes($key) } finally { $rng.Dispose() }
$env:VSH_JWT_SECRET = [Convert]::ToBase64String($key)

docker compose -p $project --env-file .env.example config --quiet
docker compose -p $project --env-file .env.example build --no-cache app
docker compose -p $project --env-file .env.example up --no-build -d --wait
Invoke-RestMethod http://127.0.0.1:58084/actuator/health
powershell -NoProfile -File .\scripts\demo.ps1 -BaseUrl http://127.0.0.1:58084
```

Follow the [README persistence steps](../README.md#check-persistence-across-restart) with this project's URL and an uploaded test avatar. Restart the two isolated services, wait for health, and read the original IDs and avatar bytes before stopping the project.

```powershell
docker compose -p $project --env-file .env.example down
docker compose -p $project --env-file .env.example up --no-build -d --wait
Invoke-RestMethod http://127.0.0.1:58084/actuator/health
# Recheck the previously saved IDs and avatar here.
docker compose -p $project --env-file .env.example stop
```

Fill in the name and SST email in the README. Match the submitted commit SHA to its [GitHub Actions run](https://github.com/shambhavishareshtha/volunteer-shift-hub/actions/workflows/ci.yml). Complete the course form and other submission requirements.
