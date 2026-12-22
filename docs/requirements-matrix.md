# Requirements and syllabus matrix

**Verified** means an automated test or local check ran successfully. **Implemented** means there is a concrete deliverable. **Blocked** identifies an execution mode this workspace could not run. **Pending** marks work outside the application, such as submitting a repository. See the [verification record](verification.md) for commands and counts.

## Lab 02

Java classes below are under `edu.sst.volunteershifthub`.

| Requirement | Implementation | Evidence |
| --- | --- | --- |
| Required organizer entity, routes, method names and DTOs | `entity.OrganizerProfile`, `controller.OrganizerProfileController` at `/api/profiles`, and four `dto.OrganizerProfile*Request/Response` types. The controller delegates `create`, `findAll`, `findById`, `replace`, `patch`, `searchByTag` to the same service method names. | Verified by `Lab02IT.profileCreateListGetReplacePatchAndCompleteTagSearch` and Newman |
| Required shift entity, routes, method names and DTOs | `entity.VolunteerShift`, `controller.VolunteerShiftController` at `/api/listings`, and four `dto.VolunteerShift*Request/Response` types. Controller delegates `create`, `findAll`, `findById`, `replace`, `patch`, `searchByTag`, `findByOwnerId` to the same service method names. | Verified by `Lab02IT.shiftCreateListGetReplacePatchAndTagSearch` and Newman |
| Service return signatures | Create, read by ID, replace and patch return `OrganizerProfileResponse` or `VolunteerShiftResponse`. List, search and shift by-owner return `List<...Response>`. | Verified by compilation and list-shaped HTTP assertions |
| Repositories and named queries | `OrganizerProfileRepository` and `VolunteerShiftRepository` extend `JpaRepository<...,Long>`. Profile defines `findByEmailIgnoreCase` and `findDistinctByTag`. Shift defines `findDistinctByTag` and `findByOwner_Id`, applying visibility in the query. | Verified by startup query validation and Lab search tests |
| Exact tags, case-insensitive, duplicate-free | `Input.tag/tags`, keyed element collections, JPQL membership predicates, and sorted DTO tag arrays | Verified by `InputTest` and both Lab route tests |
| One profile owns many shifts, existence and empty list handling | `VolunteerShift.owner` is a foreign-key association. `VolunteerShiftService.findByOwnerId` checks profile existence. | Verified by `Lab02IT` for 200 empty, valid results and missing-owner 404 |
| Generated IDs, contact email uniqueness and DTO-only responses | Identity keys, normalized `uq_profile_email`, DTO mapping in service transactions | Verified by `Lab02IT` for case variants, positive IDs, unchanged IDs and no serialized account/event objects |
| HTTP status behavior | 201 POST, 200 reads and edits, empty arrays, 400 validation and protected fields, 404 missing IDs, 409 duplicates. Auth adds 401/403. | Verified by `Lab02IT`, `WorkflowIT` and Newman |
| PUT and PATCH semantics | Separate create/replace/patch DTOs. PATCH rejects null with Jackson. Service merge checks times, capacity and ownership. Global JSON rejects unknown fields. | Verified by both Lab CRUD tests for completeness, nulls, omitted fields, protected inputs, and merged schedule |
| PostgreSQL persistence | `V1__accounts_profiles_events_and_shifts.sql`, JPA field mappings, Flyway, `ddl-auto=validate` | Verified by fresh-schema startup, DB constraint checks and restart smoke |

## Final project

| Requirement | Implementation | Evidence and status |
| --- | --- | --- |
| Java 17, wrapper, Boot, MVC, JPA, Validation and Actuator | `pom.xml`, `.mvn/wrapper`, `VolunteerShiftHubApplication`, `application.yml` | Verified by Java 17 build, source compilation, packaging and health check |
| Accounts, hashing, role, JWT issuance and current account | `Account`, `AuthService`, `AuthController`, `SecurityConfiguration`, BCrypt, JWT signature/claims/expiry/issuer/audience | Verified by `WorkflowIT.authenticationChecksCredentialsClaimsExpiryAndCors` |
| Profile ownership and protected identity | `OrganizerProfileService`, `Caller`, profile account FK/unique rule | Verified by Lab tests and cross-role API checks |
| Create, edit and publish own event | `EventService`, `EventController`, draft and published statuses, no client status updates | Verified by `WorkflowIT.draftVisibilityPublicationOwnershipDiscoveryAndPagination` and Newman |
| Shift ownership, event agreement and editing | `VolunteerShiftService.create/replace/patch`, composite event-owner FK, `ShiftRules` | Verified by Lab validation, cross-owner creation, capacity and schedule scenarios |
| Discovery, explicit timezone and stable paging | `EventRepository.discover`, `VolunteerShiftRepository.discover`, `PageResponse`, `Input.DiscoveryFilter`, `JsonConfiguration` | Verified by discovery tests for draft concealment, tag, date, range, paging, ID tie-break and full-shift filtering |
| Time/capacity/state rules and controlled transitions | Injectable clock, `ShiftRules`, locked capacity writes, explicit cancel and complete handlers | Verified by `ShiftRulesTest` and `WorkflowIT` for exact start/end, irreversible states, and edits below confirmed capacity |
| Register, sign up, cancel, sign up again, and roster | `SignupService`, `SignupRepository`, `SignupResponse` | Verified by `WorkflowIT.signupCapacityHistoryOrganizerCancellationAndNotificationOwnership`, Newman and script |
| One active signup, last place atomic, protected lock order | `VolunteerShiftRepository.lockById`, transactional writes, partial unique index `uq_signup_active`, PostgreSQL lock timeout | Verified by overlapping HTTP requests in `ConcurrencyIT`, a direct uniqueness check, and the lock timeout conflict |
| Organizer cancellation and notification in one commit | `VolunteerShiftService.cancel`, `Notification`, `uq_notification_signup_type` | Verified by signup/cancellation and double-cancellation HTTP races, injected rollback, and repeated cancellation |
| History, authorization, notifications and read state | `SignupService.mine/roster`, `NotificationService.list/markRead`, owned notification lock | Verified by `WorkflowIT`, unauthorized sign-up/notification checks and Newman |
| Consistent safe errors, correlation, 401/403, CORS/CSRF | `ApiErrorHandler`, `ErrorResponse`, `CorrelationFilter`, `SecurityConfiguration` | Verified by error body/header, role, signed JWT and preflight checks in Lab and Workflow tests |
| Avatar upload, access, replacement, cleanup | `AvatarController`, `AvatarService`, `AvatarImage`, `LocalFileStorage`, avatar metadata FK and Compose volume | Verified by HTTP upload, size and malformed-request tests, forced replacement rollback, and restart persistence |
| Migrations, constraints, query behavior and UTC | V1–V3, FK/key/check/index definitions, JPA UTC and batch fetching, count projections and fetch graphs | Verified at application startup and by integration tests. Statement-level N+1 inspection is documented in the architecture guide. |
| Validated settings and fictional idempotent demo | `AppProperties`, `.env.example`, `.gitignore`, `DemoDataRunner` and V3 seed marker | Verified by packaged startup and opt-in demo restart |
| Observability and after-commit event | `CorrelationFilter`, `ApiErrorHandler`, dev SQL profile, limited health, `SignupMetrics` | Verified by real HTTP correlation/health checks and committed signup counter assertion |
| OpenAPI + bearer and API collection | `OpenApiConfiguration`, endpoints, Postman v2.1 collection and environment | Verified JSON schema, emitted bearer and editable PATCH fields, and 58-request Newman run |
| Packaging, Compose and GitHub Actions | Maven executable JAR, `Dockerfile`, `compose.yaml`, `.github/workflows/ci.yml` | Docker image built. The isolated Compose workflow and database/avatar persistence passed. Testcontainers PostgreSQL ran the full suite. Local workflow lint passed. [Remote workflow history by commit](https://github.com/shambhavishareshtha/volunteer-shift-hub/actions/workflows/ci.yml) |
| Required project documentation and submission | README, API, architecture, viva, demo and verification documents plus this matrix | Implemented. Personal details, tested Git identity, instructor sharing and course submission pending. |

## Syllabus alignment

| Session | Application or explanation |
| --- | --- |
| 1. Backend foundations, HTTP/JSON, Git | Boot entry point, MVC JSON endpoints, Maven wrapper, and README submission/commit instructions. Publishing is pending the student's repository setup. |
| 2. REST and DTO CRUD | Lab controllers cover binding, route/query IDs, response DTOs and HTTP codes. |
| 3. Layers, DI, beans, Optional and JUnit | Constructor-injected controllers/services, repository Optional lookups, `InputTest`, `ShiftRulesTest`, and container configuration. |
| 4. PostgreSQL, Hibernate and Flyway | V1–V3 migrations, real PostgreSQL, service persistence context, Hibernate schema validation. |
| 5. Relationships, collections and N+1 | Account/profile/event/shift/signup relationships, tag tables, fetch graphs and grouped counts. The architecture explains inverse `mappedBy` and when bidirectional cascading would matter. |
| 6. Validation and errors | Jakarta validation, `Input`, `ShiftRules`, `ApiErrorHandler`, Lab HTTP failure paths. |
| 7. Pages, sort, JPQL, projections, SQL and OpenAPI | `PageResponse`, case-normalized JPQL, `ShiftCount` projection, dev SQL profile, Swagger and Postman. |
| 8. Registration and password storage | `AuthService.register`, BCrypt, account email constraint and duplicate tests. |
| 9. JWT and stateless filter chain | `SecurityConfiguration` and `Caller`; registration/login and real bearer verification. |
| 10. Roles and ownership | Request-level matchers, service owner checks, 401/403/404 boundaries and cross-user tests. |
| 11. Applications or memberships | The volunteer's signup fills and releases a place. Duplicate prevention and organizer decisions map to signup, roster and shift management. |
| 12. ACID, propagation, isolation and locking | The architecture/viva guides explain proxy, read committed, default REQUIRED, optimism and pessimism. `ConcurrencyIT` proves row serialization and rollback. |
| 13. Lifecycle | Event publication and open/terminal shift transitions through explicit methods and state tests. |
| 14. Nested resources and notifications | Nested signup and roster routes plus transactional in-app notifications, unread filter and owned read updates. |
| 15. Multipart and storage | JPEG/PNG decoding, safe-key file storage, metadata, rollback and replacement tests. |
| 16. Verification levels | JUnit/Mockito fast tests, HTTP controllers plus service/repository integration, PostgreSQL fixtures, security, race tests. |
| 17. Logging, MDC, metrics and events | `CorrelationFilter`, safe exception reporting, SQL dev profile, health, counter and after-commit listener. |
| 18. Configuration and troubleshooting | Typed settings, CLI environment variables, opt-in seed, CORS/CSRF explanation, isolated PostgreSQL recovery commands. |
| 19. Maven/containers/deployment/CI | Executable JAR, working Docker image build, Compose health and persistence, Testcontainers, pinned dependencies and tested commit instructions. [GitHub Actions workflow](https://github.com/shambhavishareshtha/volunteer-shift-hub/actions/workflows/ci.yml) |
| 20. Complete feature and submission evidence | Sign-up and cancellation workflow, schema, contract, concurrency evidence, documentation, and student submission checklist. |

DevConnect invitations and membership approvals are teaching-domain examples. Their applicable concepts appear here in signup ownership, organizer-controlled lifecycle decisions, and persisted cancellation notifications. A separate team formation or invitation feature falls outside this project's workflow.
