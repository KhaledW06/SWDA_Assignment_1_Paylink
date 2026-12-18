package com.paylink.paylink_api.audit;

import java.math.BigDecimal;
import java.time.Clock;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * Append-only audit trail. Every money movement and admin action calls record(...).
 * Kept in memory like the rest of the Phase 2 services; the audit_logs table (V3) is
 * the persistent shape.
 */
public class AuditLog {

    private final List<AuditEntry> entries = new CopyOnWriteArrayList<>();
    private final Clock clock;

    public AuditLog(Clock clock) {
        this.clock = clock;
    }

    public AuditEntry record(String actor, String action, String targetType, String targetId,
                             BigDecimal amount, String reason) {
        AuditEntry entry = new AuditEntry(actor, action, targetType, targetId, amount, reason, clock.instant());
        entries.add(entry);
        return entry;
    }

    public List<AuditEntry> entriesFor(String targetType, String targetId) {
        return entries.stream()
                .filter(e -> e.targetType().equals(targetType) && e.targetId().equals(targetId))
                .toList();
    }

    public List<AuditEntry> all() {
        return List.copyOf(entries);
    }
}
