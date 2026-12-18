package com.paylink.paylink_api.billers;

/** Normalised biller answer, whatever the protocol. code/message carry the biller's own error. */
public record BillerResult(Outcome outcome, String code, String message) {

    public enum Outcome {
        /** Biller confirmed the payment: SentToBiller -> Completed. */
        CONFIRMED,
        /** Biller refused: SentToBiller -> Failed. */
        REFUSED,
        /** Asynchronous biller accepted the request; the final answer comes by callback. */
        PENDING,
        /** No answer within the timeout: SentToBiller -> Unknown. */
        TIMEOUT,
        /** Status query: the biller has no such payment. */
        NOT_FOUND
    }

    public static BillerResult confirmed() {
        return new BillerResult(Outcome.CONFIRMED, null, null);
    }

    public static BillerResult refused(String code, String message) {
        return new BillerResult(Outcome.REFUSED, code, message);
    }

    public static BillerResult pending() {
        return new BillerResult(Outcome.PENDING, null, null);
    }

    public static BillerResult timeout() {
        return new BillerResult(Outcome.TIMEOUT, null, "No answer from biller within the timeout");
    }

    public static BillerResult notFound() {
        return new BillerResult(Outcome.NOT_FOUND, null, null);
    }
}
