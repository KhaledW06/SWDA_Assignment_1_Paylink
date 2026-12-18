package com.paylink.paylink_api.refunds;

import com.paylink.paylink_api.billpay.BillPaymentService;
import com.paylink.paylink_api.wallet.WalletService;
import java.time.Clock;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class RefundConfig {

    @Bean
    RefundService refundService(BillPaymentService payments, WalletService wallets, Clock clock) {
        return new RefundService(payments, wallets, clock);
    }
}
