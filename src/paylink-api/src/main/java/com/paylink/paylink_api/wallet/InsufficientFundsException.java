package com.paylink.paylink_api.wallet;

import java.math.BigDecimal;

/** Thrown when a hold would make the available balance negative. */
public class InsufficientFundsException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    public InsufficientFundsException(BigDecimal requested, BigDecimal available) {
        super("Insufficient funds: requested " + requested + " EGP, available " + available + " EGP");
    }
}
