# Viva guide

## A short opening

“My project is Volunteer Shift Hub. Organizers publish events, schedule shifts and manage rosters. Volunteers find open shifts, book places, and keep a history of their sign-ups. I use PostgreSQL row locks so two people cannot take the last place. When an organizer cancels, the shift, sign-ups and in-app notifications change together in one transaction.”

## Walk through three requests

**A normal request.** A volunteer sends `POST /api/listings/57/signups` with a bearer token. The correlation filter assigns a request ID, and Spring Security validates the token and the volunteer role. `SignupController.signup` builds a `Caller` from the JWT and calls `SignupService.signup`. The service starts a transaction, locks shift 57 in PostgreSQL, checks publication, timing, duplicate signup and available capacity, and saves a confirmed signup with its volunteer and shift links. It maps the signup to a DTO while the persistence context is open. Once the method commits, the API returns 201 and the signup metric increments.

**Two volunteers and the last place.** Start with one confirmed signup for a two-place shift. Both requests target the shift row and one obtains the write lock. It sees one occupied place, inserts a signup and commits. The second takes the lock, checks again, sees two occupied places, and returns `409 SHIFT_FULL`. `ConcurrencyIT` proves two different connections reached a real PostgreSQL lock and verifies the final count. A plain `@Transactional` count-plus-insert on each request can let both see a count of one at read-committed isolation.

**Shift cancellation.** `VolunteerShiftService.cancel` locks the shift, verifies ownership, sets it to cancelled, and cancels each confirmed signup while inserting one notification per signup. A failure inserting the second notification rolls all of this back, including the first notification. Once the shift is cancelled, a repeated cancellation returns the existing state. If a signup gets the lock first it can succeed and receive a cancellation notification. If cancellation gets it first, signup returns a conflict.

## Study the files in this order

1. [Architecture](architecture.md) for the domain and transaction flow.
2. [SignupController.java](../src/main/java/edu/sst/volunteershifthub/controller/SignupController.java) for the route, JWT principal and status codes.
3. [SignupService.java](../src/main/java/edu/sst/volunteershifthub/service/SignupService.java) for business rules and transaction boundaries.
4. [VolunteerShiftRepository.java](../src/main/java/edu/sst/volunteershifthub/repository/VolunteerShiftRepository.java) for the row lock and discovery query.
5. [ConcurrencyIT.java](../src/test/java/edu/sst/volunteershifthub/integration/ConcurrencyIT.java) for repeatable proof of concurrency and rollback.

Then read the [API reference](api.md), `VolunteerShiftService.cancel`, `V2__signups_notifications_and_avatars.sql`, `SecurityConfiguration`, and `AvatarService`.

## Questions and answers

1. **What does Spring Boot do?** It configures MVC, security, data access and Actuator from the dependencies and settings. `VolunteerShiftHubApplication` starts the application context and supplies the default clock.
2. **What is dependency injection here?** Spring constructs beans and gives their dependencies through constructors. `SignupController` receives a `SignupService`; the service receives repositories, a clock and an event publisher.
3. **Why have three layers?** Controllers deal with HTTP, services implement domain behavior and transactions, and repositories express data access. This lets a test call a service while still using real PostgreSQL.
4. **Why use DTOs?** `VolunteerShiftResponse` gives clients the required API fields and avoids serializing JPA proxies, linked objects and private account fields.
5. **How does validation work?** MVC applies Jakarta constraints to the DTO. `ShiftRules` checks time order and future starts. The service also checks state, ownership and existing sign-ups.
6. **What is the PUT/PATCH difference?** PUT needs every editable field. `OrganizerProfilePatchRequest` and `VolunteerShiftPatchRequest` accept omitted fields, reject explicit null, and merge their values before the service validates the change.
7. **How are IDs and ownership protected?** Flyway defines generated IDs, mappings retain ownership, and JSON rejects unexpected properties. The create shift operation derives its owner from the requested event and verifies the event belongs to the caller.
8. **How are complete tags searched?** `Input.tags` canonicalizes and deduplicates the values. The JPQL repository methods test membership in a tag collection, so searching for `env` does not match `environment`.
9. **What does `@ManyToOne` represent?** Multiple `Signup` rows may reference the same shift, and several shifts may belong to one event or profile. PostgreSQL enforces those relationships with foreign keys.
10. **What is `mappedBy`?** It identifies the inverse collection of a bidirectional association. This project reads children through repository queries. The child fields own the foreign key, such as `Signup.shift`.
11. **What is the persistence context?** It tracks managed Java entities during a transaction. Calling `Signup.cancel` changes fields on an attached entity, and Hibernate flushes the changes at commit.
12. **Why is Hibernate schema validation enabled?** The Flyway scripts define tables, constraints and indexes. Hibernate checks that the schema supports the mappings without changing it on application startup.
13. **Why use generated IDs and unique emails?** IDs are stable references. Account and profile email constraints enforce normalized uniqueness while keeping the two email namespaces distinct.
14. **What is lazy loading?** Hibernate can resolve related data only when accessed. DTO mapping takes place inside the service transaction because Open Session in View is disabled.
15. **What is N+1 and how does the project address it?** Requesting each row's related data separately can issue a query per row. The roster uses an entity graph, listing capacity uses a grouped projection, and collections batch-fetch their tags.
16. **How does a password become a stored hash?** `AuthService.register` passes the password to Spring Security's BCrypt encoder. Login uses `matches` with the saved hash.
17. **What does the JWT contain?** It contains a subject account ID, role, issuer, audience, issue time and expiry. `SecurityConfiguration` delegates HS256 signature and claim validation to Spring Security and Nimbus.
18. **Where is the signing key?** The application reads `VSH_JWT_SECRET` from the environment. It must remain stable across restarts if existing tokens should keep working.
19. **What is a security context?** Spring stores the authentication result for the current request. MVC's `@AuthenticationPrincipal` exposes its validated JWT to the controller.
20. **How are a role and ownership different?** The role allows a kind of operation. Ownership allows that operation on a particular resource. A second organizer also has `ORGANIZER` authority but fails `Caller.requireOwner` on another organizer's shift.
21. **When does an API call return 401, 403 or 404?** A missing or invalid bearer gives 401. Insufficient role or organizer ownership gives 403. Draft reads and another user's notification or sign-up are deliberately concealed using 404.
22. **What are CORS and CSRF in this app?** CORS controls which browser origins can call the API. `AppProperties` validates explicit origins. CSRF protection is disabled because this stateless API uses an explicit bearer header and avoids cookie authentication.
23. **What is an ACID transaction in this domain?** Cancellation changes the shift, confirmed sign-ups and notifications together. A database failure rolls back the whole operation, and committed state persists in PostgreSQL.
24. **What is propagation?** It describes how a method participates in a transaction when it calls another bean. The default `REQUIRED` joins a current transaction or opens one when needed. The demo seed's service calls participate in the same outer transaction.
25. **What does read committed mean?** Each statement sees committed data as of its execution, plus its transaction's own changes. After a waiting signup acquires the shift lock, its count can see the earlier signup's commit.
26. **Why can @Transactional alone allow overbooking?** Two separate read-committed transactions can both read the same count and insert different rows. Locking the shared shift row makes them take turns.
27. **Why use a pessimistic lock?** The check and update run while the shift row is protected. An optimistic design would detect conflicting versions at write time and would require a shared versioned write and a retry strategy.
28. **Why also use a partial unique index?** `uq_signup_active` guards against duplicate confirmed rows even if a caller bypasses the normal service. Cancelled rows fall outside the index, which lets a volunteer rejoin with a fresh record.
29. **Why does lock ordering matter?** Signup, cancellation, editing and completion lock the shift before checking or updating signup rows. Consistent ordering reduces deadlocks and closes opportunities to count while another writer changes availability.
30. **What if the row stays locked?** Hikari configures PostgreSQL's five-second lock timeout. A lock failure becomes `409 RESOURCE_BUSY`. The client can try a fresh request.
31. **What is Spring proxy self-invocation?** The transaction interceptor runs when code calls the proxied bean. A same-object call through `this` can bypass it, so controllers call the public transactional service operations through injected beans.
32. **What makes cancellation repeatable?** `VolunteerShiftService.cancel` returns early for a cancelled shift. A previously cancelled signup is returned unchanged, and `NotificationService.markRead` preserves the first read time.
33. **How do discovery and history differ?** Discovery filters to published events and bookable shifts. The owning volunteer's signup history includes cancellations and completed shifts. A participant can open the shift details by ID later.
34. **Why does each page sort include ID?** A unique tie-breaker makes the ordering deterministic when values such as start times match. Spring Data supplies offset and limit, and `PageResponse` stabilizes the JSON shape.
35. **Why inject a clock?** `ShiftRules` can compare deadlines using a single instant from the service. `WorkflowIT` can advance its test clock to the exact start or end without waiting.
36. **How does an avatar upload validate the file?** `AvatarImage` checks that ImageIO can decode a JPEG or PNG, bounds its dimensions and byte size, and re-encodes the pixels. The storage layer generates a UUID key.
37. **How is file replacement safe?** `AvatarService` writes the new file first, updates the metadata, and handles cleanup according to commit status. A rollback preserves the old committed key and file. A crash can leave files for later reconciliation.
38. **What is an after-commit event?** `SignupMetrics.observe` increments its counter after the signup transaction commits. The required notifications are rows written inside the shift cancellation transaction, so they roll back together.
39. **How do the concurrency tests avoid timing guesses?** `ConcurrencyIT` opens separate worker transactions, checks their backend PIDs, and queries `pg_blocking_pids` before releasing the shift lock. It checks responses and final row counts.
40. **How do unit tests and integration tests differ here?** Surefire runs fast validation and mocked rule tests. Failsafe runs the real application, HTTP, JWT, Flyway, and PostgreSQL suites. Maven `verify` executes both.
41. **Why use Docker Compose?** It starts PostgreSQL and the app with health checks and persistent named volumes. The Dockerfile builds the JAR with the pinned wrapper and runs it as a non-root user.
42. **What does CI establish?** A successful workflow runs `clean verify` with Docker available, builds the image and uploads reports and a JAR associated with the commit. Local verification has a separate evidence record in `docs/verification.md`.
43. **What mistakes did the design avoid?** A Java-only lock would leave other processes free to overbook. Accepting a request's account ID would let a caller impersonate someone. Sending notifications after the cancellation commit could lose required cancellation records. The current code uses database row locks, the bearer subject and a single transaction.
