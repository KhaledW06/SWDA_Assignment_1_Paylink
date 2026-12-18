package com.paylink.paylink_api.fraud;

import java.util.UUID;

/** Answers "did support block this account?" (FR-21). Implemented by the Accounts module. */
@FunctionalInterface
public interface AccountBlockLookup {

    boolean isBlocked(UUID accountId);
}
