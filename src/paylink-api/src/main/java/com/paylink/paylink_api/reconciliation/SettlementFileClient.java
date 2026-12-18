package com.paylink.paylink_api.reconciliation;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;

/** Downloads a biller's settlement CSV (from the mock billers' /settlement/{biller}). */
public class SettlementFileClient {

    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build();
    private final String baseUrl;

    public SettlementFileClient(String baseUrl) {
        this.baseUrl = baseUrl;
    }

    public String download(String billerCode) {
        HttpRequest request = HttpRequest.newBuilder(URI.create(baseUrl + "/" + billerCode.toLowerCase()))
                .timeout(Duration.ofSeconds(30)).GET().build();
        try {
            HttpResponse<String> response = http.send(request, HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() != 200) {
                throw new IllegalStateException("Settlement file for " + billerCode + " returned " + response.statusCode());
            }
            return response.body();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException(e);
        } catch (IOException e) {
            throw new IllegalStateException("Cannot download settlement file for " + billerCode + ": " + e.getMessage(), e);
        }
    }
}
