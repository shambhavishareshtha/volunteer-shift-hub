# API reference

The default base URL is `http://localhost:8080`. Send JSON with `Content-Type: application/json` and add `Authorization: Bearer <accessToken>` to authenticated requests. The generated OpenAPI contract is available at `/v3/api-docs`.

## Endpoints

| Method | Path | Access | Successful result |
| --- | --- | --- | --- |
| POST | `/api/auth/register` | Public | 201 account DTO |
| POST | `/api/auth/login` | Public | 200 expiring bearer token |
| GET | `/api/accounts/me` | Authenticated | 200 current account DTO |
| POST | `/api/profiles` | Organizer with no profile | 201 profile |
| GET | `/api/profiles` | Authenticated | 200 profile list |
| GET | `/api/profiles/{id}` | Authenticated | 200 profile |
| PUT | `/api/profiles/{id}` | Owning organizer | 200 complete replacement |
| PATCH | `/api/profiles/{id}` | Owning organizer | 200 merged profile |
| GET | `/api/profiles/search?tag=environment` | Authenticated | 200 matching profiles |
| POST | `/api/events` | Organizer with profile | 201 draft event |
| GET | `/api/events/{id}` | Owning organizer or authenticated reader of a published event | 200 event |
| PUT | `/api/events/{id}` | Owning organizer | 200 edited event |
| POST | `/api/events/{id}/publish` | Owning organizer | 200 published event |
| GET | `/api/events/mine` | Organizer | 200 paged owned events, including drafts |
| GET | `/api/events/discover` | Authenticated | 200 paged published events |
| POST | `/api/listings` | Organizer owning the event | 201 open shift |
| GET | `/api/listings` | Authenticated | 200 visible shifts |
| GET | `/api/listings/{id}` | Owning organizer, participant, or authenticated reader of an upcoming published open shift | 200 shift |
| PUT | `/api/listings/{id}` | Owning organizer | 200 complete replacement |
| PATCH | `/api/listings/{id}` | Owning organizer | 200 merged shift |
| GET | `/api/listings/search?tag=environment` | Authenticated | 200 visible matching shifts |
| GET | `/api/listings/by-owner/{ownerId}` | Authenticated | 200 visible shifts, 404 if profile is missing |
| GET | `/api/listings/discover` | Authenticated | 200 paged bookable shifts |
| POST | `/api/listings/{id}/cancel` | Owning organizer | 200 cancelled shift |
| POST | `/api/listings/{id}/complete` | Owning organizer | 200 completed shift |
| POST | `/api/listings/{shiftId}/signups` | Volunteer | 201 confirmed sign-up |
| POST | `/api/listings/{shiftId}/signups/{id}/cancel` | Volunteer who owns the sign-up | 200 cancelled sign-up |
| GET | `/api/listings/{shiftId}/roster` | Owning organizer | 200 paged sign-ups, including cancelled records |
| GET | `/api/signups/mine?upcoming=true` | Volunteer | 200 paged own sign-ups |
| GET | `/api/notifications?unread=true` | Authenticated | 200 paged own notifications |
| POST | `/api/notifications/{id}/read` | Recipient | 200 notification with read timestamp |
| PUT | `/api/accounts/me/avatar` | Authenticated owner | 200 metadata, multipart part `file` |
| GET | `/api/accounts/me/avatar` | Authenticated owner | 200 PNG or JPEG bytes |
| DELETE | `/api/accounts/me/avatar` | Authenticated owner | 204, including when already absent |
| GET | `/actuator/health` | Public | 200 health status when healthy |
| GET | `/v3/api-docs`, `/swagger-ui.html` | Public | OpenAPI schema and UI |

No-body POST operations use the authenticated identity and the path IDs. IDs are generated positive integers. Profile, event, and shift creation return a `Location` header pointing to the resource. Read and update routes consume and return DTOs without serializing linked JPA entities.

## Request examples

Register with `{"displayName":"Sam Reed","email":"sam@example.test","password":"Example-Only-Password-42","role":"VOLUNTEER"}`. Organizer registration uses `ORGANIZER`. Login accepts only `email` and `password`, and returns `accessToken`, `tokenType` (`Bearer`) and `expiresAt`. Account responses expose `id`, `displayName`, `email`, `role`, `createdAt` and `updatedAt`. Emails are stored in lowercase, and passwords have a minimum length of 12 characters and a limit of 72 UTF-8 bytes.

**Profile POST or PUT**

```json
{
  "organizationName": "Harbor Helpers",
  "email": "contact@example.test",
  "mission": "Organize riverside cleanups.",
  "causeTags": ["Environment", "cleanup"]
}
```

**Event POST or PUT**

```json
{
  "title": "River Cleanup",
  "description": "Collect and sort litter.",
  "location": "River Park north entrance",
  "causeTags": ["environment"]
}
```

**Shift POST**

```json
{
  "eventId": 42,
  "title": "Two-place cleanup",
  "description": "Meet at the north entrance. Collect litter in pairs.",
  "causeTags": ["environment", "cleanup"],
  "startsAt": "2030-04-02T09:00:00+05:30",
  "endsAt": "2030-04-02T11:00:00+05:30",
  "capacity": 2
}
```

Use an event ID from your own create response and choose future times. The same body without `eventId` is a shift PUT. A shift PATCH example is `{"description":"Meet by the north gate. Bring water."}`. Empty PATCH objects are permitted. Unknown keys and explicit null values return 400. PUT replaces all editable fields, including the entire tag array. PATCH tag arrays also replace the entire collection. The empty array clears tags. Tags are trimmed, converted to lowercase, deduplicated and sorted in responses. Each tag has 1 to 40 characters, starts with a letter or digit, and can contain ASCII letters, digits, spaces, underscores and hyphens. The request accepts up to 20 tags. Search takes one complete tag, case-insensitively. An empty tag filter is invalid.

**Shift response example**

```json
{
  "id": 57,
  "ownerId": 16,
  "eventId": 42,
  "title": "Two-place cleanup",
  "description": "Meet at the north entrance. Collect litter in pairs.",
  "causeTags": ["cleanup", "environment"],
  "startsAt": "2030-04-02T03:30:00Z",
  "endsAt": "2030-04-02T05:30:00Z",
  "capacity": 2,
  "remainingCapacity": 1,
  "status": "OPEN",
  "createdAt": "2030-04-01T09:00:00Z",
  "updatedAt": "2030-04-01T09:00:00Z"
}
```

The API accepts ISO-8601 timestamps with explicit offsets, stores instants, and returns UTC. Shift times are stored at PostgreSQL microsecond precision. Remaining capacity is the difference between shift capacity and confirmed sign-ups while open, and is zero after cancellation or completion. Booking also requires publication and a future start.

For avatar upload, send a multipart `PUT` to `/api/accounts/me/avatar` with the file in part `file`. The response gives `url`, `contentType`, `byteSize` and `updatedAt`. The API decodes JPEG/PNG content and limits each dimension to 2,048 pixels. An upload with a missing multipart boundary returns 400. A file over the transport size limit returns 413. Fetch the URL with the same account's bearer token.

## Discovery, history and pages

| Endpoint | Filters and order |
| --- | --- |
| Event discovery | Optional `tag` matches the event's tag. When `from` or `to` is provided, the event must have an open future shift starting in that window. Orders by event ID. |
| Shift discovery | Optional `tag` matches the shift's tag. Optional dates filter the shift's start. Requires a published event, open future shift and at least one place. Orders by start time, then ID. |
| My events | Includes drafts. Orders by ID. |
| Roster | Includes confirmed and cancelled sign-ups. Orders by creation time, then ID. |
| Sign-up history | Default `upcoming=false` returns all of the volunteer's records, newest first with descending ID on ties. With `upcoming=true`, returns confirmed sign-ups for open future shifts, sorted by start time and sign-up ID. |
| Notifications | Default `unread=false` returns the whole inbox. `unread=true` returns unread notifications only. Orders by creation time and ID descending. |

The date window uses inclusive `from` and exclusive `to`; `from` must precede `to` if both are supplied. Use `Z` or URL-encode a positive offset's plus sign as `%2B`. Page numbers start at zero, with `0 ≤ page ≤ 10000` and `1 ≤ size ≤ 100`. The default size is 20. An empty page looks like `{"items":[],"page":0,"size":20,"totalElements":0,"totalPages":0}`.

Lab shift lists and tag searches show owned shifts and other organizers' open, upcoming published shifts, including full ones. An existing owner with no visible results returns `[]`. Volunteers who have ever signed up for a shift can still retrieve its details by ID after it leaves the Lab lists and discovery. Their own history exposes confirmed and cancelled records. Draft events and shifts remain hidden from other accounts.

## Lifecycle and failure codes

- An event moves from `DRAFT` to `PUBLISHED`. Repeating publish returns the published event.
- A new shift starts in the future. While open, capacity can change as long as it covers all confirmed sign-ups. Start and end times may be changed only when there are no confirmed sign-ups and the new start is in the future. For a schedule change with confirmed volunteers, cancel the old shift and create a replacement.
- The owner can cancel an open shift or complete it strictly after its end. Repeating the same terminal operation returns the existing result. A terminal shift cannot reopen or switch to the other terminal state.
- Volunteer signup cancellation requires a confirmed signup for an open future shift. A repeated cancellation returns the original cancellation record. A valid new sign-up creates a separate record.
- A shift cancellation cancels every currently confirmed signup and creates one notification for each, atomically. Repeated read operations preserve the first read timestamp.

| HTTP status | Meaning and representative code |
| --- | --- |
| 400 | Malformed input, invalid field, parameter, merged times or capacity, `INVALID_INPUT` |
| 401 | Missing, invalid, or expired authentication, `UNAUTHENTICATED` with `WWW-Authenticate: Bearer` |
| 403 | Wrong role or organizer ownership, `FORBIDDEN` |
| 404 | Missing resource, concealed draft, another user's sign-up or notification, `NOT_FOUND` |
| 409 | `EMAIL_IN_USE`, `PROFILE_EXISTS`, `DUPLICATE_SIGNUP`, `SHIFT_FULL`, `SHIFT_NOT_ELIGIBLE`, `INVALID_SHIFT_STATE`, `SHIFT_NOT_ENDED`, `SCHEDULE_HAS_SIGNUPS`, `CAPACITY_BELOW_SIGNUPS`, or `RESOURCE_BUSY` after a lock timeout |
| 413 / 415 | Upload exceeds the transport size limit, or unsupported request content type |
| 500 | Unexpected failure, `INTERNAL_ERROR` |

```json
{
  "status": 400,
  "code": "INVALID_INPUT",
  "message": "Request validation failed.",
  "correlationId": "8950b0d4-c601-427c-8d23-0692c71709cf",
  "details": [{"field": "capacity", "message": "must be greater than 0"}]
}
```

The same correlation ID is in the `X-Correlation-Id` header. The security filter returns the same envelope for 401 and 403. Framework CORS preflight rejections use Spring's default response. Unknown database errors return 500 with a correlation ID. For a 409 `RESOURCE_BUSY`, a fresh request can retry after the competing transaction completes.
