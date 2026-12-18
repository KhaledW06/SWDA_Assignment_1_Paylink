package com.paylink.paylink_api.messaging;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import com.paylink.paylink_api.payment.Payment;
import com.paylink.paylink_api.payment.PaymentService;
import com.paylink.paylink_api.payment.state.PaymentStatus;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;

class SmsOutageTest {

    @Test
    void paymentStaysCompletedWhenSmsProviderIsDown() {
        PaymentService payments = new PaymentService();
        Payment p = payments.createPayment(new BigDecimal("350.00"));
        payments.holdFunds(p.getId());
        payments.sendToBiller(p.getId());
        payments.complete(p.getId());

        SmsGateway gateway = mock(SmsGateway.class);
        doThrow(new RuntimeException("503")).when(gateway).send(any(), any(), any());
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        when(jdbc.queryForObject(anyString(), eq(Long.class), any(), any())).thenReturn(1L);

        PaymentFinishedEvent event = new PaymentFinishedEvent(p.getId(), "R-5",
                UUID.randomUUID(), "COMPLETED", null, p.getAmount(), Instant.now());
        new NotificationService(gateway, jdbc, 3, 0).notifyCustomer(event);

        assertEquals(PaymentStatus.COMPLETED, payments.getPayment(p.getId()).getStatus());
        verify(gateway, times(8)).send(any(), any(), any());   // 1 try + 3 retries, SMS and PUSH
        verify(jdbc, times(2)).update(contains("SET status"), eq("UNDELIVERED"), eq(4), eq(1L));
    }
}
