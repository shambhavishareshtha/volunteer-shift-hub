package edu.sst.volunteershifthub.integration;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.URI;
import java.net.http.*;
import java.net.http.HttpRequest.BodyPublisher;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.SecureRandom;
import java.time.*;
import java.util.Base64;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import edu.sst.volunteershifthub.VolunteerShiftHubApplication;
import edu.sst.volunteershifthub.entity.Account;
import edu.sst.volunteershifthub.security.Caller;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.PostgreSQLContainer;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        classes = {VolunteerShiftHubApplication.class, PostgresITSupport.TestClockConfig.class})
abstract class PostgresITSupport {
    static final Instant NOW = Instant.parse("2030-04-01T10:00:00Z");
    static final String PASSWORD = "Test-Only-Password-42";
    static final String SCHEMA = "vsh_it_" + UUID.randomUUID().toString().replace("-", "");
    static final Path UPLOADS = tempUploads();
    private static final String TEST_SECRET = randomSecret();
    private static final HttpClient HTTP = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(5)).build();

    @Autowired ObjectMapper json;
    @Autowired JdbcTemplate jdbc;
    @Autowired MutableClock clock;
    @LocalServerPort int port;

    @BeforeEach
    void setClock() {
        clock.set(NOW);
    }

    @DynamicPropertySource
    static void database(DynamicPropertyRegistry properties) {
        Database database = Database.connect();
        properties.add("spring.datasource.url", database::url);
        properties.add("spring.datasource.username", database::username);
        properties.add("spring.datasource.password", database::password);
        properties.add("spring.flyway.schemas", () -> SCHEMA);
        properties.add("spring.flyway.default-schema", () -> SCHEMA);
        properties.add("vsh.jwt-secret", () -> TEST_SECRET);
        properties.add("vsh.upload-root", UPLOADS::toString);
        properties.add("vsh.cors-origins", () -> "https://demo.example.test");
        properties.add("vsh.demo.enabled", () -> "false");
    }

    record Database(String url, String username, String password) {
        private static Database database;

        static synchronized Database connect() {
            if (database == null) {
                String port = System.getenv("VSH_TEST_POSTGRES_PORT");
                if (port != null) {
                    // Explicit alternative for an isolated local PostgreSQL instance. Never use app datasource settings.
                    int portNumber = Integer.parseInt(port);
                    if (portNumber < 1 || portNumber > 65535) {
                        throw new IllegalArgumentException("VSH_TEST_POSTGRES_PORT is out of range.");
                    }
                    database = new Database("jdbc:postgresql://127.0.0.1:" + portNumber + "/postgres?currentSchema=" + SCHEMA,
                            requiredEnv("VSH_TEST_POSTGRES_USER"), requiredEnv("VSH_TEST_POSTGRES_PASSWORD"));
                } else {
                    PostgreSQLContainer<?> container = new PostgreSQLContainer<>("postgres:17.12-bookworm");
                    container.start();
                    String url = container.getJdbcUrl();
                    database = new Database(url + (url.contains("?") ? "&" : "?") + "currentSchema=" + SCHEMA,
                            container.getUsername(), container.getPassword());
                }
            }
            return database;
        }

        private static String requiredEnv(String name) {
            String setting = System.getenv(name);
            if (setting == null || setting.isBlank()) {
                throw new IllegalStateException("Set " + name + " for the isolated integration database.");
            }
            return setting;
        }
    }

    @TestConfiguration
    static class TestClockConfig {
        @Bean @Primary
        MutableClock testClock() {
            return new MutableClock();
        }
    }

    static final class MutableClock extends Clock {
        private final AtomicReference<Instant> current = new AtomicReference<>(NOW);

        void set(Instant value) { current.set(value); }
        @Override public Instant instant() { return current.get(); }
        @Override public ZoneId getZone() { return ZoneOffset.UTC; }
        @Override public Clock withZone(ZoneId zone) { return Clock.fixed(instant(), zone); }
    }

    record User(long id, String email, String token, Account.Role role) {
        Caller caller() { return new Caller(id, role); }
    }

    record Fixture(User organizer, long ownerId, long eventId, long shiftId, String tag) {}

    User user(Account.Role role) throws Exception {
        String unique = UUID.randomUUID().toString();
        String email = "test-" + unique + "@example.test";
        JsonNode account = request("POST", "/api/auth/register", null, Map.of(
                "displayName", "Test " + unique.substring(0, 8), "email", email, "password", PASSWORD,
                "role", role.name()), 201);
        assertThat(account.has("passwordHash")).isFalse();
        String token = request("POST", "/api/auth/login", null, Map.of("email", email, "password", PASSWORD), 200)
                .path("accessToken").asText();
        assertThat(token).isNotBlank();
        return new User(account.path("id").asLong(), email, token, role);
    }

    Fixture fixture(boolean published, int capacity) throws Exception {
        User owner = user(Account.Role.ORGANIZER);
        String tag = "cause-" + UUID.randomUUID().toString().substring(0, 8);
        long profileId = profile(owner, tag, tag + "@example.test");
        long eventId = request("POST", "/api/events", owner.token(), eventBody(tag), 201).path("id").asLong();
        if (published) {
            request("POST", "/api/events/" + eventId + "/publish", owner.token(), null, 200);
        }
        long shiftId = request("POST", "/api/listings", owner.token(), shiftBody(eventId, tag, capacity), 201)
                .path("id").asLong();
        return new Fixture(owner, profileId, eventId, shiftId, tag);
    }

    long profile(User owner, String tag, String contact) throws Exception {
        return request("POST", "/api/profiles", owner.token(), Map.of("organizationName", "Park Helpers",
                "mission", "Restore the park.", "email", contact, "causeTags", new String[]{tag}), 201)
                .path("id").asLong();
    }

    Map<String, Object> eventBody(String tag) {
        return Map.of("title", "Community cleanup", "description", "Collect litter",
                "location", "North gate", "causeTags", new String[]{tag});
    }

    Map<String, Object> shiftBody(long eventId, String tag, int capacity) {
        return Map.of("eventId", eventId, "title", "Cleanup shift", "description", "Meet at the north gate.",
                "causeTags", new String[]{tag}, "startsAt", NOW.plusSeconds(3600).toString(),
                "endsAt", NOW.plusSeconds(7200).toString(), "capacity", capacity);
    }

    JsonNode request(String method, String path, String token, Object body, int expected) throws Exception {
        BodyPublisher publisher = body == null ? HttpRequest.BodyPublishers.noBody()
                : HttpRequest.BodyPublishers.ofString(json.writeValueAsString(body));
        var response = send(method, path, token, "application/json", publisher);
        assertThat(response.statusCode()).as("%s %s", method, path).isEqualTo(expected);
        return response.body().length == 0 ? json.nullNode() : json.readTree(response.body());
    }

    HttpResponse<byte[]> send(String method, String path, String token, String contentType, BodyPublisher body)
            throws IOException, InterruptedException {
        var request = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + path))
                .timeout(Duration.ofSeconds(15)).method(method, body);
        if (token != null) {
            request.header("Authorization", "Bearer " + token);
        }
        if (contentType != null) {
            request.header("Content-Type", contentType);
        }
        return HTTP.send(request.build(), HttpResponse.BodyHandlers.ofByteArray());
    }

    int count(String sql, Object... args) {
        return jdbc.queryForObject(sql, Integer.class, args);
    }

    private static Path tempUploads() {
        try {
            Path path = Files.createTempDirectory("vsh-it-uploads-");
            path.toFile().deleteOnExit();
            return path;
        } catch (IOException error) {
            throw new UncheckedIOException(error);
        }
    }

    private static String randomSecret() {
        byte[] bytes = new byte[32];
        new SecureRandom().nextBytes(bytes);
        return Base64.getEncoder().encodeToString(bytes);
    }
}
