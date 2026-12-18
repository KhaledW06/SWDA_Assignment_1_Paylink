package com.paylink.paylink_api.billpay;

import com.paylink.paylink_api.accounts.AccountService;
import com.paylink.paylink_api.billers.BillerAdapterFactory;
import com.paylink.paylink_api.catalog.BillerCatalogService;
import com.paylink.paylink_api.fees.FeeCalculator;
import com.paylink.paylink_api.fraud.FraudCheckService;
import com.paylink.paylink_api.funds.PaymentFundsService;
import com.paylink.paylink_api.messaging.PaymentEventPublisher;
import com.paylink.paylink_api.wallet.WalletService;
import java.time.Clock;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;

@Configuration
@EnableScheduling
@EnableConfigurationProperties(BillPaymentProperties.class)
public class BillPaymentConfig {

    @Bean
    RetryScheduler retryScheduler(Clock clock) {
        return new RetryScheduler(clock);
    }

    /**
     * Finished payments go to RabbitMQ (exchange paylink.events) for Notifications and Reconciliation,
     * from a background thread so the broker never holds up a payment.
     */
    @Bean(destroyMethod = "shutdown")
    AsyncPaymentEventSink paymentEventSink(PaymentEventPublisher publisher,
                                           @Value("${paylink.events.queue-capacity:10000}") int queueCapacity) {
        return new AsyncPaymentEventSink(publisher::publish, queueCapacity);
    }

    @Bean
    BillPaymentService billPaymentService(AccountService accounts, WalletService wallets, BillerCatalogService catalog,
                                          FeeCalculator fees, FraudCheckService fraud, PaymentFundsService funds,
                                          BillerAdapterFactory billers, PaymentEventSink events, RetryScheduler retries,
                                          BillPaymentProperties properties, Clock clock) {
        return new BillPaymentService(accounts, wallets, catalog, fees, fraud, funds, billers, events, retries,
                properties, clock);
    }
}
