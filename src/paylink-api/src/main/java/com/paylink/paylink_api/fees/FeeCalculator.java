package com.paylink.paylink_api.fees;

import com.paylink.paylink_api.fees.strategy.FeeStrategy;
import com.paylink.paylink_api.fees.strategy.FixedFeeStrategy;
import com.paylink.paylink_api.fees.strategy.PercentageFeeStrategy;
import com.paylink.paylink_api.fees.strategy.PromotionFeeStrategy;
import com.paylink.paylink_api.fees.strategy.TieredFeeStrategy;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.util.EnumMap;
import java.util.Map;
import java.util.Objects;

/**
 * Public entry point of the Fees and Commissions module.
 * Picks the FeeStrategy for the service category and rounds once, HALF_UP to piasters.
 * The settings can be replaced at runtime by an admin (FR-24) without redeploying.
 */
public final class FeeCalculator {

    private static final int MONEY_SCALE = 2;

    private volatile FeeProperties properties;
    private volatile Map<ServiceCategory, FeeStrategy> strategies;

    public FeeCalculator(FeeProperties properties) {
        apply(properties);
    }

    public FeeQuote quote(String billerCode, ServiceCategory category, BigDecimal amount, Instant at) {
        if (amount == null || amount.compareTo(BigDecimal.ZERO) <= 0) {
            throw new IllegalArgumentException("Amount must be greater than zero");
        }
        Objects.requireNonNull(category, "category");
        FeeStrategy strategy = strategies.get(category);
        BigDecimal fee = money(strategy.calculate(new FeeRequest(billerCode, category, amount, at)));
        BigDecimal scaledAmount = money(amount);
        return new FeeQuote(scaledAmount, fee, scaledAmount.add(fee));
    }

    public BigDecimal agentCommission(BigDecimal fee) {
        return money(fee.multiply(properties.agentCommissionRate()));
    }

    public FeeProperties currentSettings() {
        return properties;
    }

    /** Swaps all fee values atomically; used by the admin endpoint. */
    public synchronized void apply(FeeProperties newProperties) {
        Objects.requireNonNull(newProperties, "properties");
        Map<ServiceCategory, FeeStrategy> built = new EnumMap<>(ServiceCategory.class);
        built.put(ServiceCategory.ELECTRICITY, new FixedFeeStrategy(newProperties.electricityFixedFee()));
        built.put(ServiceCategory.WATER, new FixedFeeStrategy(newProperties.waterFixedFee()));
        built.put(ServiceCategory.MOBILE_TOPUP, new PercentageFeeStrategy(
                newProperties.mobilePercentage(), newProperties.mobileMinimumFee()));
        built.put(ServiceCategory.INTERNET, new TieredFeeStrategy(
                newProperties.internetTierThreshold(),
                newProperties.internetFeeUpToThreshold(),
                newProperties.internetFeeAboveThreshold()));
        built.replaceAll((category, regular) -> new PromotionFeeStrategy(regular, newProperties.promotion()));
        this.strategies = built;
        this.properties = newProperties;
    }

    private static BigDecimal money(BigDecimal value) {
        return value.setScale(MONEY_SCALE, RoundingMode.HALF_UP);
    }
}
