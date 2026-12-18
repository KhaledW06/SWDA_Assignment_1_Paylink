package com.paylink.paylink_api.catalog;

import java.math.BigDecimal;
import java.util.List;

/** One thing a biller sells (e.g. "Prepaid electricity"), with its input fields and amount range. */
public record PayableService(
        String code,
        String name,
        BigDecimal minAmount,
        BigDecimal maxAmount,
        List<InputField> fields,
        boolean active) {

    public PayableService {
        fields = List.copyOf(fields);
        if (minAmount.signum() <= 0 || maxAmount.compareTo(minAmount) < 0) {
            throw new IllegalArgumentException("Invalid amount range for service " + code);
        }
    }
}
