package com.paylink.paylink_api.fraud;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.paylink.paylink_api.accounts.VerificationLevel;
import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** Fraud rules from brief sections 2.2 step 4 and 2.6 (FR-18, FR-19, FR-21). */
class FraudCheckServiceTest {

    private static final Instant T0 = Instant.parse("2026-12-18T10:00:00Z");

    private final FraudProperties properties = new FraudProperties(
            new BigDecimal("5.00"),
            new BigDecimal("10000.00"),
            new BigDecimal("5000.00"),
            new BigDecimal("30000.00"),
            5,
            Duration.ofSeconds(60),
            Duration.ofMinutes(10));

    private final Set<UUID> manuallyBlocked = new HashSet<>();
    private final FraudCheckService service = new FraudCheckService(properties, manuallyBlocked::contains);
    private final UUID account = UUID.randomUUID();

    private FraudCheckResult check(VerificationLevel level, String amount, String spentToday, Instant at) {
        return service.check(new FraudCheckRequest(account, level, new BigDecimal(amount), new BigDecimal(spentToday), at));
    }

    private FraudCheckResult basic(String amount, Instant at) {
        return check(VerificationLevel.BASIC, amount, "0.00", at);
    }

    @Test
    void normalPaymentPasses() {
        FraudCheckResult result = basic("352.50", T0);

        assertTrue(result.approved());
    }

    @Test
    void accountBlockedBySupportIsRejected() {
        manuallyBlocked.add(account);

        FraudCheckResult result = basic("100.00", T0);

        assertFalse(result.approved());
        assertEquals("BLOCKED_ACCOUNT", result.rule());
    }

    @Test
    void blockedCheckRunsFirstSoTheReasonIsTheBlock() {
        manuallyBlocked.add(account);

        assertEquals("BLOCKED_ACCOUNT", basic("999999.00", T0).rule());
    }

    @Test
    void singlePaymentMustBeBetweenFiveAndTenThousand() {
        assertEquals("PAYMENT_AMOUNT", basic("4.99", T0).rule());
        assertEquals("PAYMENT_AMOUNT", basic("10000.01", T0).rule());
        assertTrue(basic("5.00", T0).approved());
        assertTrue(check(VerificationLevel.VERIFIED, "10000.00", "0.00", T0.plusSeconds(1)).approved());
    }

    @Test
    void basicAccountCannotExceedFiveThousandPerDay() {
        assertTrue(check(VerificationLevel.BASIC, "300.00", "4700.00", T0).approved());

        FraudCheckResult over = check(VerificationLevel.BASIC, "300.00", "4800.00", T0.plusSeconds(1));
        assertFalse(over.approved());
        assertEquals("DAILY_LIMIT", over.rule());
    }

    @Test
    void verifiedAccountHasThirtyThousandDailyLimit() {
        assertTrue(check(VerificationLevel.VERIFIED, "1000.00", "29000.00", T0).approved());
        assertEquals("DAILY_LIMIT",
                check(VerificationLevel.VERIFIED, "1000.01", "29000.00", T0.plusSeconds(1)).rule());
    }

    @Test
    void sixthPaymentInsideSixtySecondsIsRejectedAndBlocksTheAccount() {
        for (int i = 0; i < 5; i++) {
            assertTrue(basic("10.00", T0.plusSeconds(i * 10L)).approved(), "payment " + (i + 1));
        }

        FraudCheckResult sixth = basic("10.00", T0.plusSeconds(50));

        assertFalse(sixth.approved());
        assertEquals("VELOCITY", sixth.rule());
        assertTrue(service.isTemporarilyBlocked(account, T0.plusSeconds(51)));
    }

    @Test
    void velocityBlockLastsTenMinutes() {
        for (int i = 0; i < 6; i++) {
            basic("10.00", T0.plusSeconds(i));
        }
        Instant blockedAt = T0.plusSeconds(5);

        assertEquals("BLOCKED_ACCOUNT", basic("10.00", blockedAt.plus(Duration.ofMinutes(9))).rule());
        assertTrue(basic("10.00", blockedAt.plus(Duration.ofMinutes(10)).plusSeconds(1)).approved());
    }

    @Test
    void paymentsOutsideTheSixtySecondWindowDoNotCount() {
        for (int i = 0; i < 5; i++) {
            basic("10.00", T0.plusSeconds(i));
        }

        assertTrue(basic("10.00", T0.plusSeconds(61)).approved());
    }

    @Test
    void rejectedPaymentsGiveAClearReason() {
        FraudCheckResult result = check(VerificationLevel.BASIC, "300.00", "4800.00", T0);

        assertTrue(result.reason().contains("5000.00"), result.reason());
    }
}
