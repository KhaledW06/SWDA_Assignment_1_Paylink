package com.paylink.paylink_api.payment.state;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class PaymentStateMachineTest {

    @Test
    void happyPathToCompletedAndRefunded() {
        PaymentStateMachine machine = new PaymentStateMachine();
        assertEquals(PaymentStatus.INITIATED, machine.currentStatus());
        assertEquals(PaymentStatus.FUNDS_HELD, machine.holdFunds());
        assertEquals(PaymentStatus.SENT_TO_BILLER, machine.sendToBiller());
        assertEquals(PaymentStatus.COMPLETED, machine.complete());
        assertEquals(PaymentStatus.REFUNDED, machine.refund());
    }

    @Test
    void unknownCanResolveToCompletedOrFailed() {
        PaymentStateMachine toCompleted = new PaymentStateMachine(PaymentStatus.UNKNOWN);
        assertEquals(PaymentStatus.COMPLETED, toCompleted.complete());

        PaymentStateMachine toFailed = new PaymentStateMachine(PaymentStatus.UNKNOWN);
        assertEquals(PaymentStatus.FAILED, toFailed.markFailed());
    }

    @Test
    void invalidTransitionThrowsIllegalPaymentStateException() {
        PaymentStateMachine machine = new PaymentStateMachine();
        assertThrows(IllegalPaymentStateException.class, machine::complete);
        assertEquals(PaymentStatus.INITIATED, machine.currentStatus());
    }
}