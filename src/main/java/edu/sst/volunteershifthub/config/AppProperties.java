package edu.sst.volunteershifthub.config;

import java.net.URI;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;

import jakarta.validation.constraints.*;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

@ConfigurationProperties("vsh")
@Validated
public record AppProperties(@NotBlank String jwtSecret, @NotBlank String jwtIssuer,
                            @NotBlank String jwtAudience, @NotNull Duration tokenLifetime,
                            @NotNull List<@NotBlank String> corsOrigins, @NotNull Path uploadRoot,
                            @Min(1) @Max(20971520) long maxAvatarBytes) {
    @AssertTrue(message = "token lifetime must be between one minute and one day")
    public boolean isTokenLifetimeValid() {
        return tokenLifetime != null && tokenLifetime.compareTo(Duration.ofMinutes(1)) >= 0
                && tokenLifetime.compareTo(Duration.ofDays(1)) <= 0;
    }

    @AssertTrue(message = "CORS entries must be explicit HTTP(S) origins")
    public boolean isCorsAllowlistValid() {
        return corsOrigins != null && corsOrigins.stream().allMatch(AppProperties::isOrigin);
    }

    private static boolean isOrigin(String value) {
        try {
            URI uri = URI.create(value);
            return ("http".equals(uri.getScheme()) || "https".equals(uri.getScheme()))
                    && uri.getHost() != null && uri.getRawUserInfo() == null && uri.getRawPath().isEmpty()
                    && uri.getRawQuery() == null && uri.getRawFragment() == null;
        } catch (IllegalArgumentException error) {
            return false;
        }
    }
}
