package com.paylink.paylink_api.messaging;

import java.util.List;
import java.util.Set;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

@Service
public class NotificationService {

    private static final Logger log = LoggerFactory.getLogger(NotificationService.class);
    private static final List<String> CHANNELS = List.of("SMS", "PUSH"); // FR-22
    private static final Set<String> NOTIFY_STATES = Set.of("COMPLETED", "REJECTED", "REFUNDED");

    private final SmsGateway gateway;
    private final JdbcTemplate jdbc;
    private final int maxRetries;
    private final long delayMs;

    public NotificationService(SmsGateway gateway, JdbcTemplate jdbc,
                               @Value("${notifications.retry.max:3}") int maxRetries,
                               @Value("${notifications.retry.delay-ms:1000}") long delayMs) {
        this.gateway = gateway;
        this.jdbc = jdbc;
        this.maxRetries = maxRetries;
        this.delayMs = delayMs;
    }

    public void notifyCustomer(PaymentFinishedEvent e) {
        if (!NOTIFY_STATES.contains(e.state())) {
            return;   // FR-22: only Completed, Rejected, Refunded
        }
        String text = textFor(e);
        for (String channel : CHANNELS) {
            sendWithRetry(e, channel, text);
        }
    }

    private void sendWithRetry(PaymentFinishedEvent e, String channel, String text) {
        Long id = insertPending(e, channel, text);
        int attempts = 0;
        // 1 first try + maxRetries retries
        while (attempts <= maxRetries) {
            attempts++;
            try {
                gateway.send(channel, e.userId().toString(), text);
                update(id, "SENT", attempts);
                return;
            } catch (Exception ex) {
                log.warn("{} attempt {} failed for payment {}: {}",
                        channel, attempts, e.paymentId(), ex.getMessage());
                sleep();
            }
        }
        update(id, "UNDELIVERED", attempts);
        log.error("{} UNDELIVERED for payment {}", channel, e.paymentId());
    }

    String textFor(PaymentFinishedEvent e) {
        return switch (e.state()) {
            case "COMPLETED" -> "Your payment " + e.reference() + " of " + e.amount() + " EGP was successful.";
            case "REJECTED"  -> "Your payment " + e.reference() + " was refused: " + e.reason();
            case "REFUNDED"  -> "Your payment " + e.reference() + " failed"
                                + (e.reason() == null ? "" : " (" + e.reason() + ")")
                                + " and " + e.amount() + " EGP is back in your wallet.";
            default -> throw new IllegalStateException("No text for state " + e.state());            
        };
    }

    private Long insertPending(PaymentFinishedEvent e, String channel, String text) {
        jdbc.update("INSERT INTO notification_log (payment_id, user_id, channel, body, status) VALUES (?,?,?,?, 'PENDING')",
                e.paymentId().toString(), e.userId().toString(), channel, text);
        return jdbc.queryForObject(
                "SELECT MAX(id) FROM notification_log WHERE payment_id = ? AND channel = ?",
                Long.class, e.paymentId().toString(), channel);
    }

    private void update(Long id, String status, int attempts) {
        jdbc.update("UPDATE notification_log SET status = ?, attempts = ?, updated_at = SYSUTCDATETIME() WHERE id = ?",
                status, attempts, id);
    }

    private void sleep() {
        try { Thread.sleep(delayMs); } catch (InterruptedException ie) { Thread.currentThread().interrupt(); }
    }
}
