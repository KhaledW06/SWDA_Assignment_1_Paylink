package com.paylink.paylink_api.fees.strategy;

import com.paylink.paylink_api.fees.FeeProperties;
import com.paylink.paylink_api.fees.FeeRequest;
import java.math.BigDecimal;
import java.util.Objects;

/**
 * Wraps the normal strategy of a category: inside the promotion window and for the
 * promoted biller the fee is 0, otherwise the wrapped strategy decides.
 */
public final class PromotionFeeStrategy implements FeeStrategy {

    private final FeeStrategy regular;
    private final FeeProperties.Promotion promotion;

    public PromotionFeeStrategy(FeeStrategy regular, FeeProperties.Promotion promotion) {
        this.regular = Objects.requireNonNull(regular, "regular");
        this.promotion = promotion;
    }

    @Override
    public BigDecimal calculate(FeeRequest request) {
        if (promotion != null && promotion.appliesTo(request.billerCode(), request.at())) {
            return BigDecimal.ZERO;
        }
        return regular.calculate(request);
    }
}
