package com.paylink.paylink_api.reconciliation;

import com.paylink.paylink_api.billpay.BillPaymentService;
import java.time.Clock;
import java.time.ZoneId;
import java.util.List;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class ReconciliationConfig {

    public record Zone(ZoneId id) {
    }

    @Bean
    Zone reconciliationZone(@Value("${paylink.business-zone:Africa/Cairo}") String zone) {
        return new Zone(ZoneId.of(zone));
    }

    @Bean
    PaymentRecords paymentRecords(BillPaymentService payments) {
        return new BillPaymentRecords(payments);
    }

    @Bean
    ReconciliationService reconciliationService(PaymentRecords records, Clock clock) {
        return new ReconciliationService(records, clock);
    }

    @Bean
    EventJournal eventJournal(Zone zone) {
        return new EventJournal(zone.id());
    }

    @Bean
    ReconciliationConsumer reconciliationConsumer(EventJournal journal) {
        return new ReconciliationConsumer(journal);
    }

    @Bean
    SettlementFileClient settlementFileClient(
            @Value("${paylink.reconciliation.settlement-url:http://localhost:9000/settlement}") String url) {
        return new SettlementFileClient(url);
    }

    @Bean
    NightlyReconciliation nightlyReconciliation(ReconciliationService service, SettlementFileClient files,
                                                @Value("${paylink.reconciliation.billers:ELECTROCO,AQUACO,TOPUPNET}") List<String> billers,
                                                Clock clock, Zone zone) {
        return new NightlyReconciliation(service, files, billers, clock, zone.id());
    }
}
