package com.paylink.paylink_api.fraud.chain;

import com.paylink.paylink_api.fraud.FraudCheckRequest;
import com.paylink.paylink_api.fraud.FraudCheckResult;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * More than maxPayments attempts inside the sliding window blocks the account
 * for blockDuration (5 in 60 s, 10 minutes, FR-19). Last in the chain so that
 * payments already rejected for another reason are not counted.
 */
public class VelocityRule extends FraudRule {

    public static final String NAME = "VELOCITY";

    private final int maxPayments;
    private final Duration window;
    private final Duration blockDuration;
    private final VelocityBlockRegistry blocks;
    private final Map<UUID, Deque<Instant>> recent = new ConcurrentHashMap<>();

    public VelocityRule(int maxPayments, Duration window, Duration blockDuration, VelocityBlockRegistry blocks) {
        this.maxPayments = maxPayments;
        this.window = window;
        this.blockDuration = blockDuration;
        this.blocks = blocks;
    }

    @Override
    protected FraudCheckResult evaluate(FraudCheckRequest request) {
        Instant at = request.at();
        Deque<Instant> times = recent.computeIfAbsent(request.accountId(), k -> new ArrayDeque<>());
        synchronized (times) {
            Instant windowStart = at.minus(window);
            while (!times.isEmpty() && !times.peekFirst().isAfter(windowStart)) {
                times.pollFirst();
            }
            times.addLast(at);
            if (times.size() > maxPayments) {
                blocks.block(request.accountId(), at.plus(blockDuration));
                return FraudCheckResult.reject(NAME,
                        "More than " + maxPayments + " payments in " + window.toSeconds() + " seconds");
            }
        }
        return FraudCheckResult.approve();
    }
}
