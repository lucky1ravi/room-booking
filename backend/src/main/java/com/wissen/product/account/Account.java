package com.wissen.product.account;

import java.time.Instant;

/** A person as the database holds them. It holds the password hash, so it never leaves the server. */
public record Account(
        long id,
        String name,
        String email,
        Role role,
        String passwordHash,
        int passwordVersion,
        int failedSignIns,
        Instant lockedUntil,
        boolean active) {

    public boolean isLocked(Instant now) {
        return lockedUntil != null && lockedUntil.isAfter(now);
    }
}
