package com.paylink.paylink_api.billers;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.HttpTimeoutException;
import java.time.Duration;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Small shared HTTP helper for adapters. Timeouts surface as HttpTimeoutException. */
final class HttpCalls {

    record Reply(int status, String body) {
    }

    private final HttpClient client;
    private final Duration timeout;

    HttpCalls(Duration timeout) {
        this.timeout = timeout;
        this.client = HttpClient.newBuilder().connectTimeout(timeout).build();
    }

    Reply get(String url, Map<String, String> headers) throws HttpTimeoutException {
        HttpRequest.Builder b = HttpRequest.newBuilder(URI.create(url)).timeout(timeout).GET();
        headers.forEach(b::header);
        return send(b.build());
    }

    Reply post(String url, String contentType, String body, Map<String, String> headers) throws HttpTimeoutException {
        HttpRequest.Builder b = HttpRequest.newBuilder(URI.create(url)).timeout(timeout)
                .header("Content-Type", contentType)
                .POST(HttpRequest.BodyPublishers.ofString(body));
        headers.forEach(b::header);
        return send(b.build());
    }

    private Reply send(HttpRequest request) throws HttpTimeoutException {
        try {
            HttpResponse<String> response = client.send(request, HttpResponse.BodyHandlers.ofString());
            return new Reply(response.statusCode(), response.body());
        } catch (HttpTimeoutException e) {
            throw e;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new BillerUnavailableException("Interrupted calling " + request.uri(), e);
        } catch (IOException e) {
            throw new BillerUnavailableException("Cannot reach " + request.uri() + ": " + e.getMessage(), e);
        }
    }

    /** Reads one field from a flat JSON object (billers return tiny flat documents). */
    static String json(String body, String field) {
        Matcher m = Pattern.compile("\"" + Pattern.quote(field) + "\"\\s*:\\s*\"?([^\",}]*)\"?").matcher(body);
        return m.find() ? m.group(1).trim() : null;
    }

    /** Reads one element from a flat XML document. */
    static String xml(String body, String tag) {
        Matcher m = Pattern.compile("<" + tag + ">([^<]*)</" + tag + ">").matcher(body);
        return m.find() ? m.group(1).trim() : null;
    }

    static String escapeJson(String value) {
        return value.replace("\\", "\\\\").replace("\"", "\\\"");
    }

    static String escapeXml(String value) {
        return value.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
    }
}
