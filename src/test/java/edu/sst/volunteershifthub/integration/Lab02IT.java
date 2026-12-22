package edu.sst.volunteershifthub.integration;

import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

import com.fasterxml.jackson.databind.JsonNode;
import edu.sst.volunteershifthub.entity.Account.Role;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.*;

class Lab02IT extends PostgresITSupport {
    @Test
    void profileCreateListGetReplacePatchAndCompleteTagSearch() throws Exception {
        User owner = user(Role.ORGANIZER);
        User other = user(Role.ORGANIZER);
        String tag = "lab-profile-" + owner.id();
        Map<String, Object> body = Map.of("organizationName", "Shore Team", "email", "Contact-" + owner.id() + "@example.test",
                "mission", "Protect the coast", "causeTags", new String[]{tag, tag.toUpperCase(Locale.ROOT), tag + "-extra"});
        JsonNode created = request("POST", "/api/profiles", owner.token(), body, 201);
        long id = created.path("id").asLong();
        String path = "/api/profiles/" + id;
        assertThat(id).isPositive();
        assertThat(created.path("accountId").asLong()).isEqualTo(owner.id());
        assertThat(created.path("email").asText()).startsWith("contact-");
        assertThat(created.path("causeTags").size()).isEqualTo(2);
        assertThat(created.has("account")).isFalse();
        assertThat(created.has("passwordHash")).isFalse();
        assertThat(request("GET", path, other.token(), null, 200)).isEqualTo(created);
        assertThat(request("GET", "/api/profiles", owner.token(), null, 200).isArray()).isTrue();
        JsonNode result = request("GET", "/api/profiles/search?tag=" + tag.toUpperCase(Locale.ROOT),
                owner.token(), null, 200);
        assertThat(result.size()).isOne();
        assertThat(result.get(0).path("id").asLong()).isEqualTo(id);
        assertThat(request("GET", "/api/profiles/search?tag=" + tag.substring(0, tag.length() - 1),
                owner.token(), null, 200).size()).isZero();

        Map<String, Object> duplicate = new HashMap<>(body);
        duplicate.put("email", created.path("email").asText().toUpperCase(Locale.ROOT));
        assertThat(request("POST", "/api/profiles", other.token(), duplicate, 409).path("code").asText())
                .isEqualTo("EMAIL_IN_USE");
        request("POST", "/api/profiles", owner.token(), body, 409);
        request("PATCH", path, other.token(), Map.of("mission", "Change by wrong owner"), 403);
        request("PUT", path, owner.token(), Map.of("mission", "Incomplete"), 400);
        request("PATCH", path, owner.token(), Map.of("accountId", other.id()), 400);
        request("PATCH", path, owner.token(), Map.of("id", id + 1), 400);
        request("PATCH", path, owner.token(), json.readTree("{\"email\":null}"), 400);
        request("PATCH", path, owner.token(), Map.of("mission", "  "), 400);

        JsonNode patched = request("PATCH", path, owner.token(), Map.of("mission", "New mission"), 200);
        assertThat(patched.path("causeTags")).isEqualTo(created.path("causeTags"));
        assertThat(patched.path("email")).isEqualTo(created.path("email"));
        JsonNode replaced = request("PUT", path, owner.token(), Map.of("organizationName", "New name",
                "email", created.path("email").asText(), "mission", "Newer mission", "causeTags", new String[0]), 200);
        assertThat(replaced.path("createdAt")).isEqualTo(created.path("createdAt"));
        assertThat(replaced.path("id").asLong()).isEqualTo(id);
        assertThat(replaced.path("causeTags").size()).isZero();
        assertThat(request("GET", "/api/profiles/search?tag=" + tag, owner.token(), null, 200).size()).isZero();
        request("GET", "/api/profiles/9223372036854775807", owner.token(), null, 404);
        assertThat(request("GET", "/api/listings/by-owner/" + id, owner.token(), null, 200).size()).isZero();
        request("GET", "/api/listings/by-owner/9223372036854775807", owner.token(), null, 404);
        assertThat(count("select count(*) from organizer_profiles where id = ?", id)).isOne();
    }

    @Test
    void shiftCreateListGetReplacePatchAndTagSearch() throws Exception {
        Fixture f = fixture(true, 2);
        String path = "/api/listings/" + f.shiftId();
        String token = f.organizer().token();
        JsonNode original = request("GET", path, token, null, 200);
        assertThat(original.path("ownerId").asLong()).isEqualTo(f.ownerId());
        assertThat(original.path("eventId").asLong()).isEqualTo(f.eventId());
        assertThat(original.path("remainingCapacity").asLong()).isEqualTo(2);
        assertThat(original.has("owner")).isFalse();
        assertThat(original.has("event")).isFalse();
        assertThat(request("GET", "/api/listings", token, null, 200).isArray()).isTrue();
        assertThat(request("GET", "/api/listings/by-owner/" + f.ownerId(), token, null, 200).size()).isOne();
        request("GET", "/api/listings/9223372036854775807", token, null, 404);

        Map<String, Object> invalid = new HashMap<>(shiftBody(f.eventId(), f.tag(), 0));
        request("POST", "/api/listings", token, invalid, 400);
        invalid.put("capacity", 2);
        invalid.put("startsAt", "2030-04-01T11:00:00");
        request("POST", "/api/listings", token, invalid, 400);
        invalid.put("startsAt", 1900000000);
        request("POST", "/api/listings", token, invalid, 400);
        invalid.put("startsAt", NOW.toString());
        request("POST", "/api/listings", token, invalid, 400);

        request("PUT", path, token, Map.of("title", "Incomplete"), 400);
        request("PATCH", path, token, Map.of("startsAt", NOW.plusSeconds(7400).toString()), 400);
        request("PATCH", path, token, Map.of("capacity", 0), 400);
        request("PATCH", path, token, json.readTree("{\"causeTags\":null}"), 400);
        request("PATCH", path, token, Map.of("eventId", f.eventId()), 400);
        request("PATCH", path, token, Map.of("status", "COMPLETED"), 400);
        request("PATCH", path, token, Map.of("createdAt", NOW.toString()), 400);
        invalid = new HashMap<>(shiftBody(f.eventId(), f.tag(), 2));
        invalid.put("ownerId", f.ownerId());
        request("POST", "/api/listings", token, invalid, 400);
        assertThat(request("PATCH", path, token, Map.of("description", "Bring a hat"), 200).path("title"))
                .isEqualTo(original.path("title"));

        Map<String, Object> replacement = new HashMap<>(shiftBody(f.eventId(), f.tag(), 3));
        replacement.remove("eventId");
        replacement.put("startsAt", "2030-04-01T16:30:00+05:30");
        replacement.put("causeTags", new String[]{f.tag(), f.tag().toUpperCase(Locale.ROOT), "park"});
        JsonNode replaced = request("PUT", path, token, replacement, 200);
        assertThat(replaced.path("id")).isEqualTo(original.path("id"));
        assertThat(replaced.path("startsAt")).isEqualTo(original.path("startsAt"));
        assertThat(replaced.path("createdAt")).isEqualTo(original.path("createdAt"));
        assertThat(replaced.path("capacity").asInt()).isEqualTo(3);
        assertThat(replaced.path("causeTags").size()).isEqualTo(2);
        JsonNode results = request("GET", "/api/listings/search?tag=" + f.tag().toUpperCase(Locale.ROOT), token, null, 200);
        assertThat(results.size()).isOne();
        assertThat(results.path(0).path("id").asLong()).isEqualTo(f.shiftId());
        assertThat(request("GET", "/api/listings/search?tag=" + f.tag() + "-none", token, null, 200).size()).isZero();
        request("PATCH", path, token, Map.of("causeTags", new String[0]), 200);
        assertThat(request("GET", "/api/listings/search?tag=" + f.tag(), token, null, 200).size()).isZero();
    }

    @Test
    void flywayMigrationsAndPostgresConstraintsProtectData() throws Exception {
        assertThat(jdbc.queryForObject("select version()", String.class)).contains("PostgreSQL 17.");
        assertThat(count("select count(*) from flyway_schema_history where success and version is not null")).isEqualTo(3);
        assertThat(count("select count(*) from pg_indexes where schemaname = ? and indexname = 'uq_signup_active'",
                SCHEMA)).isOne();
        Fixture f = fixture(true, 2);
        assertThatThrownBy(() -> jdbc.update("update volunteer_shifts set capacity = 0 where id = ?", f.shiftId()))
                .isInstanceOf(org.springframework.dao.DataIntegrityViolationException.class);
        assertThat(count("select capacity from volunteer_shifts where id = ?", f.shiftId())).isEqualTo(2);
        assertThatThrownBy(() -> jdbc.update("update volunteer_shifts set ends_at = starts_at where id = ?", f.shiftId()))
                .isInstanceOf(org.springframework.dao.DataIntegrityViolationException.class);
    }
}
