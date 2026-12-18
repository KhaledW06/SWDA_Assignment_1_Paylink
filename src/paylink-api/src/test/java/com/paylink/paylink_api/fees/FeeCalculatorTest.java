package com.paylink.paylink_api.fees;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.math.BigDecimal;
import java.time.Instant;
import org.junit.jupiter.api.Test;

/**
 * Fee rules from brief section 2.6 (FR-16, FR-17).
 * Money is compared with BigDecimal string values, never doubles.
 */
class FeeCalculatorTest {

    private static final Instant PROMO_START = Instant.parse("2026-12-01T00:00:00Z");
    private static final Instant PROMO_END = Instant.parse("2026-12-31T00:00:00Z");
    private static final Instant OUTSIDE_PROMO = Instant.parse("2026-11-15T10:00:00Z");
    private static final Instant INSIDE_PROMO = Instant.parse("2026-12-15T10:00:00Z");

    private final FeeProperties properties = new FeeProperties(
            new BigDecimal("2.50"),
            new BigDecimal("2.50"),
            new BigDecimal("0.015"),
            new BigDecimal("1.00"),
            new BigDecimal("200.00"),
            new BigDecimal("2.00"),
            new BigDecimal("4.00"),
            new BigDecimal("0.40"),
            new FeeProperties.Promotion("AQUACO", PROMO_START, PROMO_END));

    private final FeeCalculator calculator = new FeeCalculator(properties);

    private BigDecimal fee(String biller, ServiceCategory category, String amount, Instant at) {
        return calculator.quote(biller, category, new BigDecimal(amount), at).fee();
    }

    @Test
    void electricityAndWaterPayAFixedFee() {
        assertEquals(new BigDecimal("2.50"), fee("ELECTROCO", ServiceCategory.ELECTRICITY, "350.00", OUTSIDE_PROMO));
        assertEquals(new BigDecimal("2.50"), fee("AQUACO", ServiceCategory.WATER, "9000.00", OUTSIDE_PROMO));
    }

    @Test
    void quoteShowsAmountFeeAndTotalLikeSarasBill() {
        FeeQuote quote = calculator.quote("ELECTROCO", ServiceCategory.ELECTRICITY,
                new BigDecimal("350.00"), OUTSIDE_PROMO);

        assertEquals(new BigDecimal("350.00"), quote.amount());
        assertEquals(new BigDecimal("2.50"), quote.fee());
        assertEquals(new BigDecimal("352.50"), quote.total());
    }

    @Test
    void mobileTopUpIsOnePointFivePercent() {
        assertEquals(new BigDecimal("15.00"), fee("TOPUPNET", ServiceCategory.MOBILE_TOPUP, "1000.00", OUTSIDE_PROMO));
        assertEquals(new BigDecimal("1.50"), fee("TOPUPNET", ServiceCategory.MOBILE_TOPUP, "100.00", OUTSIDE_PROMO));
    }

    @Test
    void mobileTopUpFeeNeverGoesBelowOnePound() {
        // 1.5% of 50 = 0.75 -> minimum 1.00
        assertEquals(new BigDecimal("1.00"), fee("TOPUPNET", ServiceCategory.MOBILE_TOPUP, "50.00", OUTSIDE_PROMO));
    }

    @Test
    void mobileTopUpRoundsHalfUpToPiasters() {
        // 1.5% of 99.99 = 1.49985 -> 1.50
        assertEquals(new BigDecimal("1.50"), fee("TOPUPNET", ServiceCategory.MOBILE_TOPUP, "99.99", OUTSIDE_PROMO));
    }

    @Test
    void internetFeeIsTwoPoundsUpToTwoHundredInclusive() {
        assertEquals(new BigDecimal("2.00"), fee("NETCO", ServiceCategory.INTERNET, "150.00", OUTSIDE_PROMO));
        assertEquals(new BigDecimal("2.00"), fee("NETCO", ServiceCategory.INTERNET, "200.00", OUTSIDE_PROMO));
    }

    @Test
    void internetFeeIsFourPoundsAboveTwoHundred() {
        assertEquals(new BigDecimal("4.00"), fee("NETCO", ServiceCategory.INTERNET, "200.01", OUTSIDE_PROMO));
    }

    @Test
    void promotedBillerPaysNoFeeInsideThePromotionWindow() {
        assertEquals(new BigDecimal("0.00"), fee("AQUACO", ServiceCategory.WATER, "120.00", INSIDE_PROMO));
    }

    @Test
    void promotionWindowStartIsInclusiveAndEndIsExclusive() {
        assertEquals(new BigDecimal("0.00"), fee("AQUACO", ServiceCategory.WATER, "120.00", PROMO_START));
        assertEquals(new BigDecimal("2.50"), fee("AQUACO", ServiceCategory.WATER, "120.00", PROMO_END));
    }

    @Test
    void promotionDoesNotApplyToOtherBillers() {
        assertEquals(new BigDecimal("2.50"), fee("ELECTROCO", ServiceCategory.ELECTRICITY, "120.00", INSIDE_PROMO));
    }

    @Test
    void agentCommissionIsFortyPercentOfTheFee() {
        assertEquals(new BigDecimal("1.00"), calculator.agentCommission(new BigDecimal("2.50")));
        assertEquals(new BigDecimal("0.60"), calculator.agentCommission(new BigDecimal("1.50")));
        assertEquals(new BigDecimal("0.00"), calculator.agentCommission(new BigDecimal("0.00")));
    }

    @Test
    void rejectsMissingOrNonPositiveAmounts() {
        assertThrows(IllegalArgumentException.class,
                () -> calculator.quote("ELECTROCO", ServiceCategory.ELECTRICITY, null, OUTSIDE_PROMO));
        assertThrows(IllegalArgumentException.class,
                () -> calculator.quote("ELECTROCO", ServiceCategory.ELECTRICITY, BigDecimal.ZERO, OUTSIDE_PROMO));
    }
}
