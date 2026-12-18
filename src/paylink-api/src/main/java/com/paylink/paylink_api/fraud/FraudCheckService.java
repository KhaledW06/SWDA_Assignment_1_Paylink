package com.paylink.paylink_api.fraud;

import com.paylink.paylink_api.accounts.VerificationLevel;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public class FraudCheckService {

    private final FraudProperties properties;
    private final AccountBlockLookup blockLookup;
    private final Map<UUID, Deque<Instant>> recentPayments = new ConcurrentHashMap<>();
    private final Map<UUID, Instant> blockedUntil = new ConcurrentHashMap<>();

    public FraudCheckService(FraudProperties properties, AccountBlockLookup blockLookup) {
        this.properties = properties;
        this.blockLookup = blockLookup;
    }

    public FraudCheckResult check(FraudCheckRequest request) {
        UUID account = request.accountId();
        Instant at = request.at();

        if (blockLookup.isBlocked(account) || isTemporarilyBlocked(account, at)) {
            return FraudCheckResult.reject("BLOCKED_ACCOUNT", "Account is blocked");
        }

        if (request.amount().compareTo(properties.minPayment()) < 0
                || request.amount().compareTo(properties.maxPayment()) > 0) {
            return FraudCheckResult.reject("PAYMENT_AMOUNT", "Amount must be between "
                    + properties.minPayment() + " and " + properties.maxPayment() + " EGP");
        }

        BigDecimal limit = request.level() == VerificationLevel.VERIFIED
                ? properties.dailyLimitVerified()
                : properties.dailyLimitBasic();
        if (request.spentToday().add(request.amount()).compareTo(limit) > 0) {
            return FraudCheckResult.reject("DAILY_LIMIT", "Daily limit of " + limit + " EGP would be exceeded");
        }

        Deque<Instant> times = recentPayments.computeIfAbsent(account, k -> new ArrayDeque<>());
        synchronized (times) {
            Instant windowStart = at.minus(properties.velocityWindow());
            while (!times.isEmpty() && !times.peekFirst().isAfter(windowStart)) {
                times.pollFirst();
            }
            times.addLast(at);
            if (times.size() > properties.velocityMaxPayments()) {
                blockedUntil.put(account, at.plus(properties.velocityBlock()));
                return FraudCheckResult.reject("VELOCITY", "More than " + properties.velocityMaxPayments()
                        + " payments in " + properties.velocityWindow().toSeconds() + " seconds");
            }
        }

        return FraudCheckResult.approve();
    }

    public boolean isTemporarilyBlocked(UUID accountId, Instant at) {
        Instant until = blockedUntil.get(accountId);
        return until != null && at.isBefore(until);
    }
}
