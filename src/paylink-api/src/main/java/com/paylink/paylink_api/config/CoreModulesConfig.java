package com.paylink.paylink_api.config;

import com.paylink.paylink_api.accounts.AccountService;
import com.paylink.paylink_api.audit.AuditLog;
import com.paylink.paylink_api.catalog.BillerCatalogService;
import com.paylink.paylink_api.fees.FeeCalculator;
import com.paylink.paylink_api.fees.FeeProperties;
import com.paylink.paylink_api.fraud.FraudCheckService;
import com.paylink.paylink_api.fraud.FraudProperties;
import com.paylink.paylink_api.funds.PaymentFundsService;
import com.paylink.paylink_api.funds.RefundNotifier;
import com.paylink.paylink_api.messaging.PaymentEventPublisher;
import com.paylink.paylink_api.wallet.WalletService;
import java.time.Clock;
import java.time.ZoneId;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Wires the core money modules. The domain classes stay free of Spring annotations,
 * so they are unit-tested with plain constructors and only assembled here.
 */
@Configuration
@EnableConfigurationProperties({FeeProperties.class, FraudProperties.class})
public class CoreModulesConfig {

    @Bean
    Clock clock() {
        return Clock.systemUTC();
    }

    @Bean
    AuditLog auditLog(Clock clock) {
        return new AuditLog(clock);
    }

    @Bean
    WalletService walletService(AuditLog auditLog, Clock clock,
                                @Value("${paylink.business-zone:Africa/Cairo}") String zone) {
        return new WalletService(auditLog, clock, ZoneId.of(zone));
    }

    @Bean
    AccountService accountService(WalletService walletService, AuditLog auditLog) {
        return new AccountService(walletService, auditLog);
    }

    @Bean
    FraudCheckService fraudCheckService(FraudProperties properties, AccountService accountService) {
        return new FraudCheckService(properties, accountService);
    }

    @Bean
    FeeCalculator feeCalculator(FeeProperties properties) {
        return new FeeCalculator(properties);
    }

    /** Refund notifications go through the team's RabbitMQ publisher (Notifications module). */
    @Bean
    RefundNotifier refundNotifier(PaymentEventPublisher publisher) {
        return publisher::publish;
    }

    @Bean
    PaymentFundsService paymentFundsService(WalletService walletService, RefundNotifier notifier, Clock clock) {
        return new PaymentFundsService(walletService, notifier, clock);
    }

    @Bean
    BillerCatalogService billerCatalogService(AuditLog auditLog) {
        BillerCatalogService catalog = new BillerCatalogService(auditLog);
        catalog.seedDefaults();
        return catalog;
    }
}
