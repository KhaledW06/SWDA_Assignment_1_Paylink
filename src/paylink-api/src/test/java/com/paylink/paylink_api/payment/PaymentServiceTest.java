package com.paylink.paylink_api.payment;

import static org.junit.jupiter.api.Assertions.*;

import com.paylink.paylink_api.payment.state.IllegalPaymentStateException;
import com.paylink.paylink_api.payment.state.PaymentStatus;
import java.math.BigDecimal;
import java.util.NoSuchElementException;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class PaymentServiceTest {

    private final PaymentService service = new PaymentService();

    @Test
    void createPaymentStartsInitiatedAndCanBeFetched() {
        Payment p = service.createPayment(new BigDecimal("100.00"));

        assertEquals(PaymentStatus.INITIATED, p.getStatus());
        assertEquals(0, new BigDecimal("100.00").compareTo(p.getAmount()));
        assertSame(p, service.getPayment(p.getId()));
    }

    @Test
    void rejectsNullZeroAndNegativeAmounts() {
        assertThrows(IllegalArgumentException.class, () -> service.createPayment(null));
        assertThrows(IllegalArgumentException.class, () -> service.createPayment(BigDecimal.ZERO));
        assertThrows(IllegalArgumentException.class, () -> service.createPayment(new BigDecimal("-1")));
    }

    @Test
    void unknownPaymentIdThrowsNotFound() {
        assertThrows(NoSuchElementException.class, () -> service.getPayment(UUID.randomUUID()));
    }

    @Test
    void happyPathReachesCompleted() {
        UUID id = service.createPayment(new BigDecimal("50.00")).getId();

        service.holdFunds(id);
        service.sendToBiller(id);
        Payment done = service.complete(id);

        assertEquals(PaymentStatus.COMPLETED, done.getStatus());
    }

    @Test
    void initiatedPaymentCanBeRejected() {
        UUID id = service.createPayment(new BigDecimal("50.00")).getId();

        assertEquals(PaymentStatus.REJECTED, service.reject(id).getStatus());
    }

    @Test
    void billerFailureAndTimeoutAreRecorded() {
        UUID failed = service.createPayment(new BigDecimal("10.00")).getId();
        service.holdFunds(failed);
        service.sendToBiller(failed);
        assertEquals(PaymentStatus.FAILED, service.markFailed(failed).getStatus());

        UUID unknown = service.createPayment(new BigDecimal("10.00")).getId();
        service.holdFunds(unknown);
        service.sendToBiller(unknown);
        assertEquals(PaymentStatus.UNKNOWN, service.markUnknown(unknown).getStatus());
    }

    @Test
    void illegalTransitionsFromInitiatedAreRejected() {
        UUID id = service.createPayment(new BigDecimal("10.00")).getId();

        assertThrows(IllegalPaymentStateException.class, () -> service.sendToBiller(id));
        assertThrows(IllegalPaymentStateException.class, () -> service.complete(id));
        assertThrows(IllegalPaymentStateException.class, () -> service.markFailed(id));
        assertThrows(IllegalPaymentStateException.class, () -> service.markUnknown(id));
        assertThrows(IllegalPaymentStateException.class, () -> service.refund(id));
    }

    @Test
    void paymentCanBeRebuiltFromAStoredStatus() {
        Payment p = new Payment(UUID.randomUUID(), new BigDecimal("5.00"), PaymentStatus.FUNDS_HELD);

        assertEquals(PaymentStatus.FUNDS_HELD, p.getStatus());
    }
}
