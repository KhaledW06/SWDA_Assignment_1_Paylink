package com.paylink.paylink_api.fees;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class CappedPercentageFeeStrategyTest {

    @Test
    void calculatesPercentageBelowCap() {
        var strategy = new CappedPercentageFeeStrategy(new BigDecimal("0.05"), new BigDecimal("50.00"));
        assertEquals(new BigDecimal("10.00"), strategy.calculate(new BigDecimal("200.00")));
    }

    @Test
    void capsFeeAtMaximum() {
        var strategy = new CappedPercentageFeeStrategy(new BigDecimal("0.05"), new BigDecimal("50.00"));
        assertEquals(new BigDecimal("50.00"), strategy.calculate(new BigDecimal("5000.00")));
    }

    @Test
    void rejectsNegativeAmount() {
        var strategy = new CappedPercentageFeeStrategy(new BigDecimal("0.05"), new BigDecimal("50.00"));
        assertThrows(IllegalArgumentException.class, () -> strategy.calculate(new BigDecimal("-1.00")));
    }
}