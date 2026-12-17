package com.paylink.paylink_api.messaging;

public interface SmsGateway {
    /** Throws an exception if the message could not be sent. */
    void send(String channel, String to, String text);
}
