package com.paylink.paylink_api.billpay;

import java.time.Duration;
import java.util.List;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Brief 2.6: a payment in Unknown is re-queried up to 3 times (after 1, 5 and 15 minutes)
 * before it waits for reconciliation. retryDelays.size() is the number of re-queries.
 */
@ConfigurationProperties(prefix = "paylink.payments")
public record BillPaymentProperties(List<Duration> retryDelays) {

    public BillPaymentProperties {
        retryDelays = retryDelays == null
                ? List.of(Duration.ofMinutes(1), Duration.ofMinutes(5), Duration.ofMinutes(15))
                : List.copyOf(retryDelays);
    }
}
