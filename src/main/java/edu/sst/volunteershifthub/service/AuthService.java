package edu.sst.volunteershifthub.service;

import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.util.List;

import edu.sst.volunteershifthub.config.AppProperties;
import edu.sst.volunteershifthub.dto.AuthDtos.*;
import edu.sst.volunteershifthub.entity.Account;
import edu.sst.volunteershifthub.error.ApiException;
import edu.sst.volunteershifthub.repository.AccountRepository;
import edu.sst.volunteershifthub.security.Caller;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AuthService {
    private final AccountRepository accounts;
    private final PasswordEncoder passwords;
    private final JwtEncoder encoder;
    private final AppProperties properties;
    private final Clock clock;
    private final String dummyHash;

    public AuthService(AccountRepository accounts, PasswordEncoder passwords, JwtEncoder encoder,
                       AppProperties properties, Clock clock) {
        this.accounts = accounts;
        this.passwords = passwords;
        this.encoder = encoder;
        this.properties = properties;
        this.clock = clock;
        this.dummyHash = passwords.encode("unused-password-for-unknown-accounts");
    }

    @Transactional
    public AccountResponse register(RegisterRequest request) {
        String email = Input.email(request.email());
        if (request.password().getBytes(StandardCharsets.UTF_8).length > 72) {
            throw ApiException.badInput("Password exceeds 72 UTF-8 bytes.");
        }
        if (accounts.findByEmail(email).isPresent()) {
            throw ApiException.conflict("EMAIL_IN_USE", "The email is already in use.");
        }
        Account account = new Account(Input.text(request.displayName(), "displayName"), email,
                passwords.encode(request.password()), request.role(), clock.instant());
        return response(accounts.save(account));
    }

    @Transactional(readOnly = true)
    public TokenResponse login(LoginRequest request) {
        Account account = accounts.findByEmail(Input.email(request.email())).orElse(null);
        String hash = account == null ? dummyHash : account.getPasswordHash();
        if (request.password().getBytes(StandardCharsets.UTF_8).length > 72
                || !passwords.matches(request.password(), hash) || account == null) {
            throw ApiException.unauthenticated();
        }
        Instant now = clock.instant();
        Instant expires = now.plus(properties.tokenLifetime());
        JwtClaimsSet claims = JwtClaimsSet.builder().issuer(properties.jwtIssuer())
                .audience(List.of(properties.jwtAudience())).subject(account.getId().toString())
                .claim("role", account.getRole().name()).issuedAt(now).expiresAt(expires).build();
        JwsHeader header = JwsHeader.with(MacAlgorithm.HS256).type("JWT").build();
        String token = encoder.encode(JwtEncoderParameters.from(header, claims)).getTokenValue();
        return new TokenResponse(token, "Bearer", expires.truncatedTo(java.time.temporal.ChronoUnit.SECONDS));
    }

    @Transactional(readOnly = true)
    public AccountResponse current(Caller caller) {
        return accounts.findById(caller.accountId()).map(AuthService::response)
                .orElseThrow(ApiException::unauthenticated);
    }

    private static AccountResponse response(Account account) {
        return new AccountResponse(account.getId(), account.getDisplayName(), account.getEmail(),
                account.getRole(), account.getCreatedAt(), account.getUpdatedAt());
    }
}
