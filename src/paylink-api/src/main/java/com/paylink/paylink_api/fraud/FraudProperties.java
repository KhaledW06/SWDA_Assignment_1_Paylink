package com.paylink.paylink_api.fraud;

import java.math.BigDecimal;
import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;

/** Limits and velocity values from brief section 2.6, read from paylink.fraud.* */
@ConfigurationProperties(prefix = "paylink.fraud")
public record FraudProperties(
        BigDecimal minPayment,
        BigDecimal maxPayment,
        BigDecimal dailyLimitBasic,
        BigDecimal dailyLimitVerified,
        int velocityMaxPayments,
        Duration velocityWindow,
        Duration velocityBlock) {
}
