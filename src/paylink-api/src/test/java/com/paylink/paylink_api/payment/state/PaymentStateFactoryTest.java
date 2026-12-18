package com.paylink.paylink_api.payment.state;

import static org.junit.jupiter.api.Assertions.*;

import java.util.List;
import java.util.function.Function;
import org.junit.jupiter.api.Test;

class PaymentStateFactoryTest {

    @Test
    void everyStatusHasAMatchingState() {
        for (PaymentStatus status : PaymentStatus.values()) {
            assertEquals(status, PaymentStateFactory.fromStatus(status).status());
        }
    }

    @Test
    void nullStatusIsRejected() {
        assertThrows(IllegalArgumentException.class, () -> PaymentStateFactory.fromStatus(null));
    }

    @Test
    void everyOperationOnEveryStateEitherTransitionsOrFailsCleanly() {
        List<Function<PaymentState, PaymentState>> operations = List.of(
                PaymentState::holdFunds, PaymentState::reject, PaymentState::sendToBiller,
                PaymentState::complete, PaymentState::markFailed, PaymentState::markUnknown,
                PaymentState::refund);

        for (PaymentStatus status : PaymentStatus.values()) {
            for (Function<PaymentState, PaymentState> operation : operations) {
                PaymentState state = PaymentStateFactory.fromStatus(status);
                try {
                    assertNotNull(operation.apply(state));
                } catch (IllegalPaymentStateException expected) {
                    // a forbidden transition is the only acceptable failure
                }
            }
        }
    }
}
