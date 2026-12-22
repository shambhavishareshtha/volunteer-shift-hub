# Architecture

Volunteer Shift Hub runs as one Spring Boot application backed by PostgreSQL. The only external file state is the configured avatar directory.

## Relationships

```mermaid
erDiagram
    ACCOUNT ||--o| ORGANIZER_PROFILE : owns
    ACCOUNT ||--o| AVATAR : owns
    ORGANIZER_PROFILE ||--o{ EVENT : owns
    ORGANIZER_PROFILE ||--o{ VOLUNTEER_SHIFT : owns
    EVENT ||--o{ VOLUNTEER_SHIFT : schedules
    ACCOUNT ||--o{ SIGNUP : volunteers
    VOLUNTEER_SHIFT ||--o{ SIGNUP : receives
    ACCOUNT ||--o{ NOTIFICATION : receives
    SIGNUP ||--o| NOTIFICATION : references
    ORGANIZER_PROFILE ||--o{ PROFILE_TAG : classifies
    EVENT ||--o{ EVENT_TAG : classifies
    VOLUNTEER_SHIFT ||--o{ SHIFT_TAG : classifies
```

Entities use generated bigint keys. Foreign keys represent actual JPA associations. A composite foreign key on `volunteer_shifts(event_id, owner_id)` enforces agreement with the event owner in PostgreSQL. Tag collections use separate keyed tables. Each relationship is navigable from the side used by the services. A bidirectional inverse `mappedBy` collection would leave the foreign key owned by the child and would add another collection to synchronize. The API queries child collections through repositories. Flyway owns DDL and Hibernate validates the mapped schema at startup.

## Request flow

```mermaid
flowchart LR
    HTTP --> CorrelationFilter
    CorrelationFilter --> SecurityFilterChain
    SecurityFilterChain --> Controller
    Controller --> Service
    Service --> Repository
    Repository --> PostgreSQL
    Service --> DTO
    DTO --> HTTP
    Service -. avatar bytes .-> FileStorage
```

Spring MVC binds and validates request DTOs. Controllers ask the service to perform a business operation. Services enforce domain rules, run transactions, call Spring Data JPA repositories and explicitly map DTOs. Spring's container builds these dependencies through constructors. A read-only service transaction keeps lazy associations available during mapping, and `spring.jpa.open-in-view=false` closes the persistence context before serialization.

Queries apply visibility and filtering in PostgreSQL. Signup history and roster fetch the needed shift and volunteer in the main query with an entity graph. Notification pages fetch their signup the same way. Shift collections use a grouped count projection for all page or list IDs and batch loading of lazy tags. Ordering always includes a unique ID. In the `dev` profile, inspect `org.hibernate.SQL` for a count query, page query, batched tag queries and any accidental repeated SQL. SQL values stay out of logs.

## Authentication and ownership

`SecurityConfiguration` delegates JWT encoding and verification to Spring Security and Nimbus. It accepts HS256, requires the configured issuer and audience, and validates expiry, the account ID subject and the role claim. `AuthService` uses BCrypt for password hashing. `Caller` extracts the subject and role from the validated principal. Route rules enforce broad roles while services compare account IDs at the resource boundary. Shift ownership is derived through the authenticated owner's event and profile. There is no client-supplied account identity in sign-up or notification requests.

Security is stateless. Authorization comes from a bearer header supplied by the client and the server does not use a browser credential cookie, so CSRF protection is disabled. Explicit HTTP(S) origins are allowed through configured CORS; credentials are disabled. The correlation filter sets a server-generated ID in the response and MDC, and clears it when the request exits. The exception advice returns safe messages without rejected input values, database errors or token details.

## Sign-up and row locking

1. `SignupService.signup` starts a service transaction and calls `VolunteerShiftRepository.lockById` with `PESSIMISTIC_WRITE` to lock the shift row.
2. After acquiring the lock, it checks publication, the shift state and start time, the volunteer's active signup and the count of confirmed places.
3. It saves a confirmed signup within the transaction. The partial unique index `uq_signup_active` further enforces uniqueness for confirmed rows while keeping cancelled history.
4. PostgreSQL releases the lock at commit. The next waiting transaction sees the updated count and returns `SHIFT_FULL` if the previous request took the last place.

At PostgreSQL's default read-committed isolation, two unlocked transactions can each see the same old count and commit different rows. A transaction boundary gives atomicity to each request. Taking the shared shift row lock gives both requests a common point of serialization. The signup index enforces uniqueness per volunteer and shift, while the shared row lock enforces capacity across volunteers. The app applies the same shift-first order to signup, volunteer cancellation, shift editing, cancellation and completion. A five-second PostgreSQL lock timeout maps to `409 RESOURCE_BUSY`. Transaction boundaries are on public service methods called through Spring's proxy. Calling a transactional method through `this` would bypass the interceptor.

Event publishing only moves forward. If publication races a signup, the signup checks the event state it can see after it has locked the shift. Signup can be retried after publication commits. No shift writer acquires an event write lock, and event edits and publication serialize on the event row.

## Organizer cancellation

`VolunteerShiftService.cancel` locks the shift. If it is already cancelled, the operation returns immediately. Otherwise the service changes the shift state and visits confirmed sign-ups in ID order. It records the cancellation reason and timestamp and inserts one `Notification` for each affected sign-up. All writes commit or roll back together. A racing volunteer either commits their signup first and receives a cancellation notification, or sees the closed shift and receives 409. A lock wait exceeding five seconds can also return `RESOURCE_BUSY` for genuine contention.

The test suite sends two authenticated HTTP calls while a separate coordinator holds the shift row. It waits for PostgreSQL to report two distinct backends in the coordinator Another test adds a temporary constraint in the isolated schema that makes the second notification insert fail. It verifies that the shift, both sign-ups and the first notification all roll back. `SignupMetrics` observes confirmed sign-up events after commit and increments a Micrometer counter. Cancellation notifications are normal business records inserted before commit.

## Avatar consistency

`AvatarImage` checks the decoded JPEG/PNG format, size and dimensions, then re-encodes the pixels. `LocalFileStorage` uses generated UUID keys under a configured directory. Original names, extensions and declared MIME types do not control storage or response content type.

`AvatarService.upload` locks the owning account, writes a new unique file, and updates the avatar row. A transaction synchronization deletes the previous file on commit and deletes the new file on known rollback. If an existing file is removed, its metadata commits before the file is deleted. The media operation takes a shared account lock until it has read the bytes. That prevents replacement from removing the current file during a read. Replacements and removals on the same account serialize. If file cleanup fails or the commit outcome is unknown, the app logs the cleanup issue.

A process crash between the filesystem write and transaction completion, or after a commit and before file cleanup, can leave an orphan file. The filesystem participates through compensating cleanup and a shared durable upload directory. Reconcile unreferenced UUID files while writes are paused and back up the database and upload volume together.

## Delivery choices

Spring Boot dependency management keeps the stack compatible on Java 17. The Maven Wrapper pins Maven and verifies the distribution checksum. Docker Compose supplies PostgreSQL and long-lived volumes, and GitHub Actions runs the actual Maven verification lifecycle with Testcontainers before packaging. Migrations advance with numbered scripts. For deployment rollback, use a prior compatible image or restore a matched database and avatar backup when schema changes demand it. The demo seed is an explicit opt-in transaction and uses a persisted seed marker.
