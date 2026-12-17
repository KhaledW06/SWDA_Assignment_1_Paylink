package com.paylink.paylink_api.messaging;

import java.time.Duration;
import java.util.Map;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.web.client.RestTemplateBuilder;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestTemplate;

@Component
public class HttpSmsGateway implements SmsGateway {

    private final RestTemplate http;
    private final String url;

    public HttpSmsGateway(RestTemplateBuilder builder,
                          @Value("${sms.gateway.url}") String url) {
        this.http = builder.setConnectTimeout(Duration.ofSeconds(2))
                           .setReadTimeout(Duration.ofSeconds(3))
                           .build();
        this.url = url;
    }

    @Override
    public void send(String channel, String to, String text) {
        // a 503 or a connection error throws an exception, which the service catches
        http.postForEntity(url, Map.of("channel", channel, "to", to, "text", text), String.class);
    }
}
