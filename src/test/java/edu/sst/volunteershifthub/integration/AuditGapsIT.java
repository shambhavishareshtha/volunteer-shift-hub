package edu.sst.volunteershifthub.integration;

import java.net.http.HttpRequest;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import com.fasterxml.jackson.databind.JsonNode;
import edu.sst.volunteershifthub.entity.Account.Role;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;

import static org.assertj.core.api.Assertions.*;

class AuditGapsIT extends PostgresITSupport {
    private static final String AVATAR = "/api/accounts/me/avatar";

    @Test
    void swaggerDescribesOnlyTheOptionalLabPatchFields() throws Exception {
        JsonNode api = request("GET", "/v3/api-docs", null, null, 200);
        assertThat(api.at("/security/0/bearerAuth").isArray()).isTrue();
        assertThat(api.at("/paths/~1api~1auth~1login/post/security").size()).isZero();
        assertThat(api.at("/paths/~1api~1auth~1register/post/security").isArray()).isTrue();
        assertPatchSchema(api, "OrganizerProfilePatchRequest", "organizationName", "email", "mission", "causeTags");
        assertPatchSchema(api, "VolunteerShiftPatchRequest", "title", "description", "causeTags",
                "startsAt", "endsAt", "capacity");
        assertThat(send("GET", "/swagger-ui/index.html", null, null, HttpRequest.BodyPublishers.noBody()).statusCode())
                .isEqualTo(200);
    }

    @Test
    void multipartWithoutBoundaryIsInvalidInputRatherThanServerFailure() throws Exception {
        User owner = user(Role.VOLUNTEER);
        var response = send("PUT", AVATAR, owner.token(), "multipart/form-data",
                HttpRequest.BodyPublishers.ofString("missing multipart framing"));
        assertThat(response.statusCode()).isEqualTo(400);
        JsonNode error = json.readTree(response.body());
        assertThat(error.path("code").asText()).isEqualTo("INVALID_INPUT");
        assertThat(response.headers().firstValue("X-Correlation-Id")).contains(error.path("correlationId").asText());
        assertThat(count("select count(*) from avatars where account_id = ?", owner.id())).isZero();
    }

    @Test
    void avatarMultipartLimitRejectsOversizedFileBeforeWritingMetadata() throws Exception {
        User owner = user(Role.ORGANIZER);
        String boundary = "auditAvatarBoundary";
        var publisher = HttpRequest.BodyPublishers.concat(
                HttpRequest.BodyPublishers.ofString("--" + boundary
                        + "\r\nContent-Disposition: form-data; name=\"file\"; filename=\"upload.png\""
                        + "\r\nContent-Type: image/png\r\n\r\n"),
                HttpRequest.BodyPublishers.ofByteArray(new byte[5 * 1024 * 1024 + 1]),
                HttpRequest.BodyPublishers.ofString("\r\n--" + boundary + "--\r\n"));
        var response = send("PUT", AVATAR, owner.token(), "multipart/form-data; boundary=" + boundary, publisher);
        assertThat(response.statusCode()).isEqualTo(413);
        assertThat(json.readTree(response.body()).path("code").asText()).isEqualTo("PAYLOAD_TOO_LARGE");
        assertThat(count("select count(*) from avatars where account_id = ?", owner.id())).isZero();
    }

    @Test
    void suppliedIdentityCannotReadHistoryAndDatabaseRejectsMismatchedShiftOwner() throws Exception {
        Fixture f = fixture(true, 2);
        User foreignOrganizer = user(Role.ORGANIZER);
        long foreignProfile = profile(foreignOrganizer, f.tag() + "-other", f.tag() + "-other@example.test");
        User participant = user(Role.VOLUNTEER);
        User outsider = user(Role.VOLUNTEER);
        String path = "/api/listings/" + f.shiftId();
        assertThatThrownBy(() -> jdbc.update("update volunteer_shifts set owner_id = ? where id = ?",
                foreignProfile, f.shiftId())).isInstanceOf(DataIntegrityViolationException.class);
        assertThat(request("GET", path, participant.token(), null, 200).path("ownerId").asLong()).isEqualTo(f.ownerId());

        request("POST", path + "/signups", participant.token(), Map.of("volunteerId", outsider.id()), 201);
        assertThat(count("select count(*) from signups where shift_id = ? and volunteer_id = ?", f.shiftId(),
                participant.id())).isOne();
        request("POST", path + "/cancel", f.organizer().token(), null, 200);
        var history = request("GET", "/api/signups/mine?volunteerId=" + participant.id(), outsider.token(), null, 200);
        var inbox = request("GET", "/api/notifications?recipientId=" + participant.id(), outsider.token(), null, 200);
        assertThat(history.path("items").size()).isZero();
        assertThat(inbox.path("items").size()).isZero();
        assertThat(request("GET", "/api/signups/mine", participant.token(), null, 200).path("totalElements").asInt())
                .isOne();
        assertThat(request("GET", "/api/notifications", participant.token(), null, 200).path("totalElements").asInt())
                .isOne();
    }

    private void assertPatchSchema(JsonNode api, String name, String... expected) {
        JsonNode schema = api.path("components").path("schemas").path(name);
        List<String> fields = new ArrayList<>();
        schema.path("properties").fieldNames().forEachRemaining(fields::add);
        assertThat(fields).containsExactlyInAnyOrder(expected);
        assertThat(schema.path("required").size()).isZero();
    }
}
