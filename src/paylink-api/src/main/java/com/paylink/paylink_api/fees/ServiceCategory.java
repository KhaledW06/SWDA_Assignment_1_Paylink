package com.paylink.paylink_api.fees;

/** The kind of bill a biller service collects; decides which fee rule applies. */
public enum ServiceCategory {
    ELECTRICITY,
    WATER,
    MOBILE_TOPUP,
    INTERNET
}
