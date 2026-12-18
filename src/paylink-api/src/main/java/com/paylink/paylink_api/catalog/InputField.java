package com.paylink.paylink_api.catalog;

/** A value the customer must type before paying, e.g. meterNumber with a regex (FR-7). */
public record InputField(String name, String label, String pattern) {
}
