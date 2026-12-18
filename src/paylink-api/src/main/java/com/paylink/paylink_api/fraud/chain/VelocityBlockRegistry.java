package com.paylink.paylink_api.fraud.chain;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/** Temporary blocks written by VelocityRule and read by BlockedAccountRule. */
public class VelocityBlockRegistry {

    private final Map<UUID, Instant> blockedUntil = new ConcurrentHashMap<>();

    public void block(UUID accountId, Instant until) {
        blockedUntil.merge(accountId, until, (a, b) -> a.isAfter(b) ? a : b);
    }

    public boolean isBlocked(UUID accountId, Instant at) {
        Instant until = blockedUntil.get(accountId);
        return until != null && at.isBefore(until);
    }
}
