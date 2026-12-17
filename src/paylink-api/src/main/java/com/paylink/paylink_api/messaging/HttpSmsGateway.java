package com.paylink.paylink_api.messaging;

import java.time.Duration;
import java.util.Map;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.web.client.RestClient;


@Component
public class HttpSmsGateway implements SmsGateway {

    private final RestTemplate http;
    private final String url;

    public HttpSmsGateway(@Value("${sms.gateway.url}") String url) {
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(Duration.ofSeconds(2));
        factory.setReadTimeout(Duration.ofSeconds(3));

        this.http = RestClient.builder()
                .requestFactory(factory)
                .build();
        this.url = url;
    }
    @Override
    public void send(String channel, String to, String text) {
        // a 503 or a connection error throws an exception, which the service catches
        http.post()
                .uri(url)
                .contentType(MediaType.APPLICATION_JSON)
                .body(Map.of("channel", channel, "to", to, "text", text))
                .retrieve()
                .toBodilessEntity();
    }
}
