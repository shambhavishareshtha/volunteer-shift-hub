package edu.sst.volunteershifthub.security;

import edu.sst.volunteershifthub.entity.Account;
import edu.sst.volunteershifthub.error.ApiException;
import org.springframework.security.oauth2.jwt.Jwt;

public record Caller(long accountId, Account.Role role) {
    public static Caller from(Jwt jwt) {
        return new Caller(Long.parseLong(jwt.getSubject()), Account.Role.valueOf(jwt.getClaimAsString("role")));
    }

    public void requireRole(Account.Role expected) {
        if (role != expected) {
            throw ApiException.forbidden();
        }
    }

    public boolean owns(long ownerAccountId) {
        return accountId == ownerAccountId;
    }

    public void requireOwner(long ownerAccountId) {
        if (!owns(ownerAccountId)) {
            throw ApiException.forbidden();
        }
    }
}
