package com.paylink.paylink_api.billers;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Configuration;

/** Binds paylink.billers.* (URLs, 10 s timeout) for the adapters. */
@Configuration
@EnableConfigurationProperties(BillerProperties.class)
public class BillerIntegrationConfig {
}
