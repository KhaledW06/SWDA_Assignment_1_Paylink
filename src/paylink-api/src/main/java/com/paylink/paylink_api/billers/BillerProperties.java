package com.paylink.paylink_api.billers;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Where the billers live and how long to wait (brief 2.6: 10 s timeout for live billers).
 * callbackBaseUrl is the address TopUpNet uses to reach PayLink.
 */
@ConfigurationProperties(prefix = "paylink.billers")
public record BillerProperties(
        String electrocoUrl,
        String aquacoUrl,
        String topupnetUrl,
        String callbackBaseUrl,
        Duration timeout) {
}
