package com.paylink.paylink_api.billers;

/** The biller could not be reached for an inquiry (inquiries are safe to retry, unlike payments). */
public class BillerUnavailableException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    public BillerUnavailableException(String message, Throwable cause) {
        super(message, cause);
    }
}
