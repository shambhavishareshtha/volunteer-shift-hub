package edu.sst.volunteershifthub.dto;

import java.time.Instant;

import edu.sst.volunteershifthub.entity.Account;
import jakarta.validation.constraints.*;

public final class AuthDtos {
    private AuthDtos() {}

    public record RegisterRequest(@NotBlank @Size(max = 100) String displayName,
                                  @NotBlank @Email @Size(max = 254) String email,
                                  @NotBlank @Size(min = 12, max = 72) String password,
                                  @NotNull Account.Role role) {}
    public record LoginRequest(@NotBlank @Email @Size(max = 254) String email,
                               @NotBlank @Size(max = 72) String password) {}
    public record AccountResponse(long id, String displayName, String email, Account.Role role,
                                  Instant createdAt, Instant updatedAt) {}
    public record TokenResponse(String accessToken, String tokenType, Instant expiresAt) {}
}
