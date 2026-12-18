package com.paylink.paylink_api.billpay;

import java.time.Instant;

/**
 * Command pattern: one queued re-query of an Unknown payment. The scheduler does not know what
 * a retry does; it only runs commands whose time has come. A command is an object, so it can be
 * listed, counted and (later) persisted, which a plain scheduled method call cannot.
 */
public interface RetryCommand {

    Instant dueAt();

    String describe();

    void execute();
}
