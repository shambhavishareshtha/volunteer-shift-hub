package edu.sst.volunteershifthub.config;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.List;
import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.nimbusds.jose.jwk.source.ImmutableSecret;
import edu.sst.volunteershifthub.error.CorrelationFilter;
import edu.sst.volunteershifthub.error.ErrorResponse;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.core.DelegatingOAuth2TokenValidator;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.*;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;
import org.springframework.security.oauth2.server.resource.authentication.JwtGrantedAuthoritiesConverter;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.security.web.access.AccessDeniedHandler;
import org.springframework.web.cors.CorsConfiguration;

import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

@Configuration
class SecurityConfiguration {
    @Bean
    SecurityFilterChain filterChain(HttpSecurity http, UrlBasedCorsConfigurationSource cors, ObjectMapper json)
            throws Exception {
        JwtGrantedAuthoritiesConverter roles = new JwtGrantedAuthoritiesConverter();
        roles.setAuthoritiesClaimName("role");
        roles.setAuthorityPrefix("ROLE_");
        JwtAuthenticationConverter authentication = new JwtAuthenticationConverter();
        authentication.setJwtGrantedAuthoritiesConverter(roles);

        AuthenticationEntryPoint unauthenticated = (request, response, error) -> {
            response.setHeader(HttpHeaders.WWW_AUTHENTICATE, "Bearer");
            writeError(json, response, 401, "UNAUTHENTICATED", "Valid authentication is required.");
        };
        AccessDeniedHandler forbidden = (request, response, error) ->
                writeError(json, response, 403, "FORBIDDEN", "You do not have permission for this action.");

        return http.csrf(AbstractHttpConfigurer::disable)
                .cors(config -> config.configurationSource(cors))
                .sessionManagement(config -> config.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .requestCache(AbstractHttpConfigurer::disable)
                .exceptionHandling(config -> config.authenticationEntryPoint(unauthenticated)
                        .accessDeniedHandler(forbidden))
                .oauth2ResourceServer(config -> config.authenticationEntryPoint(unauthenticated)
                        .accessDeniedHandler(forbidden).jwt(jwt -> jwt.jwtAuthenticationConverter(authentication)))
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers(HttpMethod.POST, "/api/auth/register", "/api/auth/login").permitAll()
                        .requestMatchers(HttpMethod.GET, "/actuator/health", "/v3/api-docs", "/v3/api-docs/**",
                                "/swagger-ui.html", "/swagger-ui/**").permitAll()
                        .requestMatchers(HttpMethod.GET, "/api/events/mine", "/api/listings/*/roster").hasRole("ORGANIZER")
                        .requestMatchers(HttpMethod.POST, "/api/profiles", "/api/events", "/api/events/*/publish",
                                "/api/listings", "/api/listings/*/cancel", "/api/listings/*/complete").hasRole("ORGANIZER")
                        .requestMatchers(HttpMethod.PUT, "/api/profiles/*", "/api/events/*", "/api/listings/*").hasRole("ORGANIZER")
                        .requestMatchers(HttpMethod.PATCH, "/api/profiles/*", "/api/listings/*").hasRole("ORGANIZER")
                        .requestMatchers(HttpMethod.POST, "/api/listings/*/signups",
                                "/api/listings/*/signups/*/cancel").hasRole("VOLUNTEER")
                        .requestMatchers("/api/signups/mine").hasRole("VOLUNTEER")
                        .anyRequest().authenticated())
                .httpBasic(AbstractHttpConfigurer::disable)
                .formLogin(AbstractHttpConfigurer::disable)
                .logout(AbstractHttpConfigurer::disable)
                .headers(Customizer.withDefaults())
                .build();
    }

    private void writeError(ObjectMapper json, HttpServletResponse response, int status, String code,
                            String message) throws java.io.IOException {
        response.setStatus(status);
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        json.writeValue(response.getOutputStream(), ErrorResponse.of(status, code, message));
    }

    @Bean
    UrlBasedCorsConfigurationSource corsConfigurationSource(AppProperties properties) {
        CorsConfiguration cors = new CorsConfiguration();
        cors.setAllowedOrigins(properties.corsOrigins());
        cors.setAllowedMethods(List.of("GET", "HEAD", "POST", "PUT", "PATCH", "DELETE", "OPTIONS"));
        cors.setAllowedHeaders(List.of(HttpHeaders.AUTHORIZATION, HttpHeaders.CONTENT_TYPE));
        cors.setExposedHeaders(List.of(CorrelationFilter.HEADER, HttpHeaders.LOCATION, HttpHeaders.WWW_AUTHENTICATE));
        cors.setAllowCredentials(false);
        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/**", cors);
        return source;
    }

    @Bean
    PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    @Bean
    SecretKey signingKey(AppProperties properties) {
        byte[] bytes;
        try {
            bytes = Base64.getDecoder().decode(properties.jwtSecret());
        } catch (IllegalArgumentException error) {
            throw new IllegalStateException("VSH_JWT_SECRET must be a valid base64 value.");
        }
        if (bytes.length < 32) {
            throw new IllegalStateException("VSH_JWT_SECRET must contain at least 32 random bytes before encoding.");
        }
        return new SecretKeySpec(bytes, "HmacSHA256");
    }

    @Bean
    JwtEncoder jwtEncoder(SecretKey key) {
        return new NimbusJwtEncoder(new ImmutableSecret<>(key));
    }

    @Bean
    JwtDecoder jwtDecoder(SecretKey key, AppProperties properties, Clock clock) {
        NimbusJwtDecoder decoder = NimbusJwtDecoder.withSecretKey(key).macAlgorithm(MacAlgorithm.HS256).build();
        JwtTimestampValidator timestamps = new JwtTimestampValidator(Duration.ZERO);
        timestamps.setClock(clock);
        decoder.setJwtValidator(new DelegatingOAuth2TokenValidator<>(
                timestamps, new JwtIssuerValidator(properties.jwtIssuer()),
                new JwtClaimValidator<List<String>>("aud", audience ->
                        audience != null && audience.contains(properties.jwtAudience())),
                new JwtClaimValidator<Instant>("exp", expires -> expires != null && expires.isAfter(clock.instant())),
                new JwtClaimValidator<String>("sub", SecurityConfiguration::isAccountId),
                new JwtClaimValidator<String>("role", role -> "ORGANIZER".equals(role) || "VOLUNTEER".equals(role))));
        return decoder;
    }

    private static boolean isAccountId(String subject) {
        try {
            return Long.parseLong(subject) > 0;
        } catch (NumberFormatException error) {
            return false;
        }
    }
}
