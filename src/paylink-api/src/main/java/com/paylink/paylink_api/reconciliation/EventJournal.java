package com.paylink.paylink_api.reconciliation;

import com.paylink.paylink_api.messaging.PaymentFinishedEvent;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Map;
import java.util.TreeMap;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Reconciliation's own copy of finished payments, filled from RabbitMQ events (ADR 0002/0003):
 * it does not read Payment Processing's tables to build daily totals (FR-28).
 * Redelivered events overwrite the same reference, so counting is idempotent.
 */
public class EventJournal {

    public record DailyTotals(long completed, BigDecimal completedAmount, long rejected, long refunded) {
    }

    private final Map<String, PaymentFinishedEvent> latestByReference = new ConcurrentHashMap<>();
    private final ZoneId zone;

    public EventJournal(ZoneId zone) {
        this.zone = zone;
    }

    public void record(PaymentFinishedEvent event) {
        latestByReference.put(event.reference(), event);
    }

    public int size() {
        return latestByReference.size();
    }

    public Map<LocalDate, DailyTotals> dailyTotals() {
        Map<LocalDate, DailyTotals> totals = new TreeMap<>();
        for (PaymentFinishedEvent e : latestByReference.values()) {
            LocalDate day = e.occurredAt().atZone(zone).toLocalDate();
            DailyTotals t = totals.getOrDefault(day, new DailyTotals(0, BigDecimal.ZERO.setScale(2), 0, 0));
            totals.put(day, switch (e.state()) {
                case "COMPLETED" -> new DailyTotals(t.completed() + 1, t.completedAmount().add(e.amount()),
                        t.rejected(), t.refunded());
                case "REJECTED" -> new DailyTotals(t.completed(), t.completedAmount(), t.rejected() + 1, t.refunded());
                case "REFUNDED" -> new DailyTotals(t.completed(), t.completedAmount(), t.rejected(), t.refunded() + 1);
                default -> t;
            });
        }
        return totals;
    }
}
