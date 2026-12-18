package com.paylink.paylink_api.messaging;

import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;

class NotificationServiceTest {

    private PaymentFinishedEvent completed() {
        return new PaymentFinishedEvent(UUID.randomUUID(), "R1", UUID.randomUUID(),
                "COMPLETED", null, new BigDecimal("350.00"), Instant.now());
    }

    @Test
    void retriesThreeTimesThenMarksUndelivered() {
        SmsGateway gateway = mock(SmsGateway.class);
        doThrow(new RuntimeException("503")).when(gateway).send(any(), any(), any());
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        when(jdbc.queryForObject(anyString(), eq(Long.class), any(), any())).thenReturn(1L);

        new NotificationService(gateway, jdbc, 3, 0).notifyCustomer(completed());

        verify(gateway, times(8)).send(any(), any(), any());   // SMS 4 + PUSH 4
        verify(jdbc, times(2)).update(contains("SET status"), eq("UNDELIVERED"), eq(4), eq(1L));
    }

    @Test
    void stopsRetryingAfterSuccess() {
        SmsGateway gateway = mock(SmsGateway.class);
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        when(jdbc.queryForObject(anyString(), eq(Long.class), any(), any())).thenReturn(1L);

        new NotificationService(gateway, jdbc, 3, 0).notifyCustomer(completed());

        verify(gateway, times(2)).send(any(), any(), any());   // one try each channel
        verify(jdbc, times(2)).update(contains("SET status"), eq("SENT"), eq(1), eq(1L));
    }

    @Test
    void ignoresStatesThatAreNotFinished() {
        SmsGateway gateway = mock(SmsGateway.class);
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        PaymentFinishedEvent initiated = new PaymentFinishedEvent(UUID.randomUUID(), "R2",
                UUID.randomUUID(), "INITIATED", null, new BigDecimal("10.00"), Instant.now());

        new NotificationService(gateway, jdbc, 3, 0).notifyCustomer(initiated);

        verifyNoInteractions(gateway);
        verifyNoInteractions(jdbc);
    }

    @Test
    void sendsForRejectedAndRefundedToo() {
        for (String state : new String[] {"REJECTED", "REFUNDED"}) {
            SmsGateway gateway = mock(SmsGateway.class);
            JdbcTemplate jdbc = mock(JdbcTemplate.class);
            when(jdbc.queryForObject(anyString(), eq(Long.class), any(), any())).thenReturn(1L);
            PaymentFinishedEvent e = new PaymentFinishedEvent(UUID.randomUUID(), "R3",
                    UUID.randomUUID(), state, "insufficient funds", new BigDecimal("5.00"), Instant.now());

            new NotificationService(gateway, jdbc, 3, 0).notifyCustomer(e);

            verify(gateway, times(2)).send(any(), any(), any());   // SMS + PUSH
        }
    }

    @Test
    void refundSmsTellsTheCustomerWhy() {
        NotificationService service = new NotificationService(mock(SmsGateway.class), mock(JdbcTemplate.class), 0, 0);
        PaymentFinishedEvent refunded = new PaymentFinishedEvent(UUID.randomUUID(), "R9", UUID.randomUUID(),
                "REFUNDED", "AQ-422 Amount is above the bill amount", new BigDecimal("122.50"), Instant.now());

        String text = service.textFor(refunded);

        org.junit.jupiter.api.Assertions.assertTrue(text.contains("AQ-422 Amount is above the bill amount"), text);
        org.junit.jupiter.api.Assertions.assertTrue(text.contains("122.50 EGP is back in your wallet"), text);
    }

    @Test
    void textForUnexpectedStateFailsLoudly() {
        PaymentFinishedEvent initiated = new PaymentFinishedEvent(UUID.randomUUID(), "R9",
                UUID.randomUUID(), "INITIATED", null, new BigDecimal("1.00"), Instant.now());
        NotificationService service = new NotificationService(mock(SmsGateway.class), mock(JdbcTemplate.class), 3, 0);

        org.junit.jupiter.api.Assertions.assertThrows(IllegalStateException.class,
                () -> service.textFor(initiated));
    }    
}
