# Demonstration

Start the application and database first. No seed data is required for the script or the Postman collection. They generate a new run identifier and use real IDs returned by the API.

## Run the PowerShell demonstration

From the project root on Windows:

```powershell
powershell -NoProfile -File .\scripts\demo.ps1 -BaseUrl http://localhost:8080
```

On a machine with PowerShell 7, the equivalent is `pwsh -NoProfile -File ./scripts/demo.ps1 -BaseUrl http://localhost:8080`.

The script verifies public health, registers and logs in two organizers and three volunteers, creates an organizer profile, drafts an event, and adds a two-place cleanup shift. It proves that a volunteer receives 404 when reading the draft shift. After the organizer publishes the event, the volunteer discovers the shift by its run-specific cause tag and signs up. The competing organizer's cancellation receives 403. The owner then cancels twice. The volunteer's history shows the cancelled signup, and the unread inbox contains exactly one notification tied to that signup.

For the separate last-place demonstration, the script adds a fresh two-place shift, fills one place, and starts two authenticated HTTP requests without awaiting either one first. It requires one 201, one 409 with `SHIFT_FULL`, and exactly two confirmed rows in the roster. See `ConcurrencyIT.twoDifferentVolunteersCompeteForExactlyOneRemainingPlace` for the deterministic version that proves both PostgreSQL transactions waited on the same row.

## Demonstrate it manually with Swagger UI or Postman

1. Register two organizers and a volunteer with distinct fictional emails. Log in as each and keep their bearer tokens in the client. In Swagger UI, switch the authorized token when changing roles.
2. As the first organizer, call `POST /api/profiles`, then `POST /api/events`. Save the returned profile and event IDs. Create a shift with `POST /api/listings`, the returned event ID, `capacity: 2`, tag `environment`, and explicit future timestamps. Save the shift ID.
3. As the volunteer, call `GET /api/listings/{shiftId}` while the event is draft. Expect 404. As the first organizer, call `POST /api/events/{eventId}/publish`.
4. Switch to the volunteer and call `GET /api/listings/discover?tag=environment`. Locate your shift and call `POST /api/listings/{shiftId}/signups`. Expect 201 and one place remaining on the shift detail. Store the signup ID.
5. Switch to the competing organizer and call `POST /api/listings/{shiftId}/cancel`. Expect 403. Switch to the owner and repeat it twice. Expect 200 both times and state `CANCELLED`.
6. As the volunteer, call `GET /api/signups/mine` and `GET /api/notifications?unread=true`. Match the returned signup ID and expect one cancellation notice. Use its notification ID in `POST /api/notifications/{id}/read` and view the unread inbox again.

The Postman **Main workflow** repeats these calls and also demonstrates both Lab modules, capacity conflicts, signup cancellation, rejoining, roster permissions, and notification ownership. Run the separate avatar requests after selecting a local JPEG or PNG. For the final-place race, use the script above or run `sh ./mvnw -Dit.test=ConcurrencyIT verify` with Docker or the isolated PostgreSQL test configuration. In Windows PowerShell, quote dotted Maven properties, for example `.\mvnw.cmd '-Dit.test=ConcurrencyIT' verify`.
