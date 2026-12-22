package edu.sst.volunteershifthub.integration;

import java.awt.Color;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.net.URI;
import java.net.http.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import javax.imageio.ImageIO;

import com.fasterxml.jackson.databind.JsonNode;
import edu.sst.volunteershifthub.entity.Account.Role;
import io.micrometer.core.instrument.MeterRegistry;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.*;

import static org.assertj.core.api.Assertions.*;

class WorkflowIT extends PostgresITSupport {
    @Autowired JwtEncoder encoder;
    @Autowired MeterRegistry meters;

    @Test
    void authenticationChecksCredentialsClaimsExpiryAndCors() throws Exception {
        User volunteer = user(Role.VOLUNTEER);
        assertThat(request("GET", "/api/accounts/me", volunteer.token(), null, 200).path("id").asLong())
                .isEqualTo(volunteer.id());
        request("POST", "/api/auth/register", null, Map.of("displayName", "Duplicate",
                "email", volunteer.email().toUpperCase(java.util.Locale.ROOT), "password", PASSWORD, "role", "VOLUNTEER"), 409);
        request("POST", "/api/auth/login", null, Map.of("email", volunteer.email(), "password", "incorrect-password"), 401);
        request("GET", "/api/accounts/me", "invalid-token", null, 401);
        request("POST", "/api/auth/register", null, Map.of("displayName", "Bad role",
                "email", "badrole@example.test", "password", PASSWORD, "role", 0), 400);
        byte[] wrongKey = new byte[32];
        new java.security.SecureRandom().nextBytes(wrongKey);
        JwtEncoder wrongEncoder = new NimbusJwtEncoder(new com.nimbusds.jose.jwk.source.ImmutableSecret<>(wrongKey));
        request("GET", "/api/accounts/me", token(wrongEncoder, volunteer, "volunteer-shift-hub",
                "volunteer-shift-hub-api"), null, 401);
        request("GET", "/api/accounts/me", token(encoder, volunteer, "other-issuer", "volunteer-shift-hub-api"), null, 401);
        request("GET", "/api/accounts/me", token(encoder, volunteer, "volunteer-shift-hub", "other-audience"), null, 401);
        var denied = send("GET", "/api/accounts/me", null, null, HttpRequest.BodyPublishers.noBody());
        JsonNode error = json.readTree(denied.body());
        assertThat(denied.statusCode()).isEqualTo(401);
        assertThat(denied.headers().firstValue("WWW-Authenticate")).contains("Bearer");
        assertThat(denied.headers().firstValue("X-Correlation-Id")).contains(error.path("correlationId").asText());
        assertThat(preflight("https://demo.example.test").headers().firstValue("Access-Control-Allow-Origin"))
                .contains("https://demo.example.test");
        assertThat(preflight("https://other.example.test").statusCode()).isEqualTo(403);
        clock.set(NOW.plusSeconds(1800));
        request("GET", "/api/accounts/me", volunteer.token(), null, 401);
    }

    @Test
    void draftVisibilityPublicationOwnershipDiscoveryAndPagination() throws Exception {
        Fixture f = fixture(false, 2);
        User volunteer = user(Role.VOLUNTEER);
        User other = user(Role.ORGANIZER);
        String v = volunteer.token();
        String event = "/api/events/" + f.eventId();
        String shift = "/api/listings/" + f.shiftId();
        request("GET", event, v, null, 404);
        request("GET", shift, v, null, 404);
        request("POST", shift + "/signups", v, null, 404);
        assertThat(request("GET", "/api/listings/search?tag=" + f.tag(), v, null, 200).size()).isZero();
        assertThat(request("GET", "/api/listings/by-owner/" + f.ownerId(), v, null, 200).size()).isZero();
        assertThat(request("GET", "/api/listings", v, null, 200).findValues("id"))
                .noneMatch(id -> id.asLong() == f.shiftId());
        assertThat(request("GET", "/api/events/discover?tag=" + f.tag(), v, null, 200)
                .path("totalElements").asInt()).isZero();
        assertThat(request("GET", "/api/events/mine", f.organizer().token(), null, 200)
                .path("items").get(0).path("status").asText()).isEqualTo("DRAFT");
        request("POST", event + "/publish", other.token(), null, 403);
        request("PUT", event, other.token(), eventBody(f.tag()), 403);
        request("POST", "/api/listings", other.token(), shiftBody(f.eventId(), f.tag(), 2), 403);
        request("POST", "/api/profiles", v, Map.of("organizationName", "Test", "mission", "Test",
                "email", "blocked@example.test", "causeTags", List.of()), 403);
        request("GET", shift + "/roster", v, null, 403);
        request("GET", shift + "/roster", other.token(), null, 403);
        request("POST", shift + "/cancel", other.token(), null, 403);
        request("PUT", event, f.organizer().token(), eventBody(f.tag()), 200);
        assertThat(request("POST", event + "/publish", f.organizer().token(), null, 200).path("status").asText())
                .isEqualTo("PUBLISHED");
        request("POST", event + "/publish", f.organizer().token(), null, 200);
        request("GET", event, v, null, 200);
        assertThat(request("GET", "/api/events/discover?tag=" + f.tag() + "&from=2030-04-01T11:00:00Z",
                v, null, 200).path("totalElements").asInt()).isOne();
        String discover = "/api/listings/discover?tag=" + f.tag();
        long secondId = request("POST", "/api/listings", f.organizer().token(), shiftBody(f.eventId(), f.tag(), 2), 201)
                .path("id").asLong();
        JsonNode firstPage = request("GET", discover + "&size=1", v, null, 200);
        assertThat(firstPage.path("totalElements").asInt()).isEqualTo(2);
        assertThat(firstPage.path("totalPages").asInt()).isEqualTo(2);
        assertThat(firstPage.path("items").path(0).path("id").asLong()).isEqualTo(f.shiftId());
        assertThat(request("GET", discover + "&size=1&page=1", v, null, 200)
                .path("items").path(0).path("id").asLong()).isEqualTo(secondId);
        assertThat(request("GET", discover + "&to=2030-04-01T11:00:00Z", v, null, 200)
                .path("totalElements").asInt()).isZero();
        request("GET", discover + "&size=101", v, null, 400);
        request("GET", discover + "&from=2030-04-01T11:00:00", v, null, 400);
        request("GET", discover + "&from=2030-04-01T12:00:00Z&to=2030-04-01T11:00:00Z", v, null, 400);
    }

    @Test
    void signupCapacityHistoryOrganizerCancellationAndNotificationOwnership() throws Exception {
        Fixture f = fixture(true, 2);
        User a = user(Role.VOLUNTEER);
        User b = user(Role.VOLUNTEER);
        User c = user(Role.VOLUNTEER);
        String shift = "/api/listings/" + f.shiftId();
        String owner = f.organizer().token();
        double metricsBefore = meters.counter("vsh.signups.confirmed").count();
        long first = request("POST", shift + "/signups", a.token(), null, 201).path("id").asLong();
        assertThat(request("GET", shift, a.token(), null, 200).path("remainingCapacity").asInt()).isOne();
        assertThat(request("POST", shift + "/signups", a.token(), null, 409).path("code").asText())
                .isEqualTo("DUPLICATE_SIGNUP");
        request("POST", shift + "/signups", b.token(), null, 201);
        assertThat(request("POST", shift + "/signups", c.token(), null, 409).path("code").asText()).isEqualTo("SHIFT_FULL");
        assertThat(request("GET", "/api/listings/discover?tag=" + f.tag(), c.token(), null, 200)
                .path("totalElements").asInt()).isZero();
        assertThat(request("PATCH", shift, owner, Map.of("capacity", 1), 409).path("code").asText())
                .isEqualTo("CAPACITY_BELOW_SIGNUPS");
        assertThat(request("PATCH", shift, owner, Map.of("endsAt", NOW.plusSeconds(8000).toString()), 409)
                .path("code").asText()).isEqualTo("SCHEDULE_HAS_SIGNUPS");
        assertThat(request("PATCH", shift, owner, Map.of("capacity", 3), 200).path("remainingCapacity").asInt()).isOne();
        request("PATCH", shift, owner, Map.of("capacity", 2), 200);
        String cancellation = shift + "/signups/" + first + "/cancel";
        request("POST", cancellation, b.token(), null, 404);
        JsonNode cancelled = request("POST", cancellation, a.token(), null, 200);
        assertThat(cancelled.path("cancellationReason").asText()).isEqualTo("VOLUNTEER");
        assertThat(request("POST", cancellation, a.token(), null, 200)).isEqualTo(cancelled);
        assertThat(request("GET", shift, a.token(), null, 200).path("remainingCapacity").asInt()).isOne();
        long second = request("POST", shift + "/signups", a.token(), null, 201).path("id").asLong();
        assertThat(second).isGreaterThan(first);
        assertThat(request("GET", "/api/signups/mine?upcoming=true", a.token(), null, 200)
                .path("totalElements").asInt()).isOne();
        assertThat(request("GET", shift + "/roster?size=1", owner, null, 200).path("totalElements").asInt()).isEqualTo(3);
        assertThat(meters.counter("vsh.signups.confirmed").count()).isEqualTo(metricsBefore + 3);

        request("POST", shift + "/cancel", owner, null, 200);
        request("POST", shift + "/cancel", owner, null, 200);
        request("PATCH", shift, owner, Map.of("capacity", 5), 409);
        request("POST", shift + "/complete", owner, null, 409);
        request("POST", shift + "/signups", c.token(), null, 409);
        request("GET", shift, c.token(), null, 404);
        assertThat(request("GET", shift, a.token(), null, 200).path("status").asText()).isEqualTo("CANCELLED");
        assertThat(request("GET", "/api/listings/search?tag=" + f.tag(), a.token(), null, 200).size()).isZero();
        assertThat(request("GET", "/api/signups/mine?upcoming=true", a.token(), null, 200)
                .path("totalElements").asInt()).isZero();
        JsonNode history = request("GET", "/api/signups/mine", a.token(), null, 200).path("items");
        assertThat(history.size()).isEqualTo(2);
        assertThat(history.path(0).path("cancellationReason").asText()).isEqualTo("SHIFT_CANCELLED");
        assertThat(history.path(1).path("cancellationReason").asText()).isEqualTo("VOLUNTEER");
        assertThat(count("select count(*) from signups where shift_id = ? and status = 'CONFIRMED'", f.shiftId())).isZero();
        assertThat(count("select count(*) from notifications n join signups s on s.id = n.signup_id where s.shift_id = ?",
                f.shiftId())).isEqualTo(2);

        JsonNode inbox = request("GET", "/api/notifications?unread=true", a.token(), null, 200);
        assertThat(inbox.path("totalElements").asInt()).isOne();
        long notification = inbox.path("items").get(0).path("id").asLong();
        String readPath = "/api/notifications/" + notification + "/read";
        request("POST", readPath, b.token(), null, 404);
        request("POST", readPath, owner, null, 404);
        JsonNode read = request("POST", readPath, a.token(), null, 200);
        clock.set(NOW.plusSeconds(1));
        assertThat(request("POST", readPath, a.token(), null, 200)).isEqualTo(read);
        assertThat(request("GET", "/api/notifications?unread=true", a.token(), null, 200)
                .path("totalElements").asInt()).isZero();
        assertThat(request("GET", "/api/notifications", c.token(), null, 200).path("totalElements").asInt()).isZero();
    }

    @Test
    void completionAndSignupUseStrictClockBoundaries() throws Exception {
        Fixture f = fixture(true, 2);
        User a = user(Role.VOLUNTEER);
        User b = user(Role.VOLUNTEER);
        String shift = "/api/listings/" + f.shiftId();
        long id = request("POST", shift + "/signups", a.token(), null, 201).path("id").asLong();
        clock.set(NOW.plusSeconds(3600));
        String aToken = login(a);
        request("POST", shift + "/signups", login(b), null, 409);
        request("POST", shift + "/signups/" + id + "/cancel", aToken, null, 409);
        request("GET", shift, login(b), null, 404);
        clock.set(NOW.plusSeconds(7200));
        String ownerToken = login(f.organizer());
        request("POST", shift + "/complete", ownerToken, null, 409);
        clock.set(NOW.plusSeconds(7201));
        assertThat(request("POST", shift + "/complete", ownerToken, null, 200).path("status").asText())
                .isEqualTo("COMPLETED");
        request("POST", shift + "/complete", ownerToken, null, 200);
        request("POST", shift + "/cancel", ownerToken, null, 409);
        request("GET", shift, login(a), null, 200);
        assertThat(count("select count(*) from signups where id = ? and status = 'CONFIRMED'", id)).isOne();
    }

    @Test
    void avatarValidatesBytesPreservesOldFileOnRollbackAndRestrictsAccess() throws Exception {
        User owner = user(Role.ORGANIZER);
        User other = user(Role.VOLUNTEER);
        String path = "/api/accounts/me/avatar";
        byte[] png = image("png", Color.BLUE);
        byte[] jpeg = image("jpeg", Color.RED);
        assertThat(upload(owner, "fake.png", "image/png", new byte[]{1, 2, 3}).statusCode()).isEqualTo(400);
        var first = upload(owner, "incorrect-name.jpeg", "application/octet-stream", png);
        assertThat(first.statusCode()).isEqualTo(200);
        assertThat(json.readTree(first.body()).path("contentType").asText()).isEqualTo("image/png");
        byte[] previous = media(owner.token()).body();
        assertThat(previous).isNotEmpty();
        assertThat(media(null).statusCode()).isEqualTo(401);
        assertThat(media(other.token()).statusCode()).isEqualTo(404);
        assertThat(fileCount()).isOne();

        jdbc.execute("alter table avatars add constraint test_reject_jpeg check (account_id <> " + owner.id()
                + " or content_type <> 'image/jpeg')");
        try {
            assertThat(upload(owner, "valid.jpg", "image/jpeg", jpeg).statusCode()).isEqualTo(500);
            assertThat(media(owner.token()).body()).isEqualTo(previous);
            assertThat(fileCount()).isOne();
        } finally {
            jdbc.execute("alter table avatars drop constraint test_reject_jpeg");
        }

        assertThat(upload(owner, "valid.jpg", "image/jpeg", jpeg).statusCode()).isEqualTo(200);
        var replacement = media(owner.token());
        assertThat(replacement.headers().firstValue("Content-Type")).contains("image/jpeg");
        assertThat(replacement.body()).isNotEqualTo(previous);
        assertThat(fileCount()).isOne();
        request("DELETE", path, owner.token(), null, 204);
        request("DELETE", path, owner.token(), null, 204);
        assertThat(media(owner.token()).statusCode()).isEqualTo(404);
        assertThat(fileCount()).isZero();
    }

    @Test
    void generatedOpenApiAndHealthAreAvailable() throws Exception {
        JsonNode health = request("GET", "/actuator/health", null, null, 200);
        assertThat(health.path("status").asText()).isEqualTo("UP");
        assertThat(health.has("components")).isFalse();
        JsonNode openApi = request("GET", "/v3/api-docs", null, null, 200);
        assertThat(openApi.at("/components/securitySchemes/bearerAuth/scheme").asText()).isEqualTo("bearer");
        assertThat(openApi.path("paths").has("/api/listings/{id}/cancel")).isTrue();
    }

    private String login(User user) throws Exception {
        return request("POST", "/api/auth/login", null, Map.of("email", user.email(), "password", PASSWORD), 200)
                .path("accessToken").asText();
    }

    private String token(JwtEncoder encoder, User user, String issuer, String audience) {
        var claims = JwtClaimsSet.builder().subject(Long.toString(user.id())).issuer(issuer).audience(List.of(audience))
                .issuedAt(NOW).expiresAt(NOW.plusSeconds(1800)).claim("role", user.role().name()).build();
        return encoder.encode(JwtEncoderParameters.from(JwsHeader.with(MacAlgorithm.HS256).build(), claims)).getTokenValue();
    }

    private HttpResponse<Void> preflight(String origin) throws Exception {
        var request = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + "/api/profiles"))
                .timeout(Duration.ofSeconds(5)).header("Origin", origin)
                .header("Access-Control-Request-Method", "GET").header("Access-Control-Request-Headers", "Authorization")
                .method("OPTIONS", HttpRequest.BodyPublishers.noBody()).build();
        return HttpClient.newHttpClient().send(request, HttpResponse.BodyHandlers.discarding());
    }

    private byte[] image(String format, Color color) throws Exception {
        var image = new BufferedImage(2, 2, BufferedImage.TYPE_INT_RGB);
        image.setRGB(0, 0, color.getRGB());
        var output = new ByteArrayOutputStream();
        assertThat(ImageIO.write(image, format, output)).isTrue();
        return output.toByteArray();
    }

    private HttpResponse<byte[]> upload(User user, String filename, String contentType, byte[] bytes) throws Exception {
        String boundary = "VolunteerShiftAvatarBoundary";
        String headers = "--" + boundary + "\r\nContent-Disposition: form-data; name=\"file\"; filename=\""
                + filename + "\"\r\nContent-Type: " + contentType + "\r\n\r\n";
        var body = HttpRequest.BodyPublishers.concat(HttpRequest.BodyPublishers.ofString(headers),
                HttpRequest.BodyPublishers.ofByteArray(bytes),
                HttpRequest.BodyPublishers.ofString("\r\n--" + boundary + "--\r\n", StandardCharsets.US_ASCII));
        return send("PUT", "/api/accounts/me/avatar", user.token(), "multipart/form-data; boundary=" + boundary, body);
    }

    private HttpResponse<byte[]> media(String token) throws Exception {
        return send("GET", "/api/accounts/me/avatar", token, null, HttpRequest.BodyPublishers.noBody());
    }

    private long fileCount() throws Exception {
        try (var files = Files.list(UPLOADS)) {
            return files.count();
        }
    }
}
