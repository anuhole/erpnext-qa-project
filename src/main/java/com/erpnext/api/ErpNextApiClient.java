package com.erpnext.api;

import com.erpnext.config.ConfigReader;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.net.CookieManager;
import java.net.CookiePolicy;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.StringJoiner;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Lightweight, thread-safe Java 17 HTTP client for ERPNext (Frappe) REST APIs.
 * Uses token authentication when apiKey/apiSecret are configured, and falls back
 * to session-cookie login (/api/method/login) using username/password otherwise.
 */
public final class ErpNextApiClient {
    private static final Logger LOG = LoggerFactory.getLogger(ErpNextApiClient.class);
    private static final ObjectMapper MAPPER = new ObjectMapper();
    private static final Pattern CSRF_ASSIGNMENT = Pattern.compile("frappe\\.csrf_token\\s*=\\s*[\"']([^\"']+)[\"']");
    private static final Pattern CSRF_JSON = Pattern.compile("\"csrf_token\"\\s*:\\s*\"([^\"]+)\"");

    private final String baseUrl;
    private final Duration timeout;
    private final String authHeader;
    private final HttpClient httpClient;
    private final Object authLock = new Object();

    private volatile boolean sessionAuthenticated;
    private volatile String csrfToken;

    public ErpNextApiClient() {
        this(
                ConfigReader.getBaseUrl(),
                ConfigReader.getApiKey(),
                ConfigReader.getApiSecret(),
                ConfigReader.getUsername(),
                ConfigReader.getPassword(),
                (long) ConfigReader.getTimeout()
        );
    }

    public ErpNextApiClient(String baseUrl, String apiKey, String apiSecret,
                            String username, String password, long timeoutMs) {
        if (baseUrl == null || baseUrl.isBlank()) {
            throw new IllegalArgumentException("ERPNext baseUrl must not be blank.");
        }
        this.baseUrl = baseUrl.endsWith("/") ? baseUrl.substring(0, baseUrl.length() - 1) : baseUrl;
        this.timeout = Duration.ofMillis(timeoutMs > 0 ? timeoutMs : 30_000L);

        boolean hasTokenAuth = apiKey != null && !apiKey.isBlank() && apiSecret != null && !apiSecret.isBlank();
        this.authHeader = hasTokenAuth ? "token " + apiKey.trim() + ":" + apiSecret.trim() : null;

        HttpClient.Builder builder = HttpClient.newBuilder()
                .connectTimeout(this.timeout)
                .followRedirects(HttpClient.Redirect.NORMAL);
        if (!hasTokenAuth) {
            builder.cookieHandler(new CookieManager(null, CookiePolicy.ACCEPT_ALL));
        }
        this.httpClient = builder.build();

        if (hasTokenAuth) {
            LOG.info("Initialized ErpNextApiClient with Token auth against {}", this.baseUrl);
        } else {
            LOG.info("apiKey/apiSecret not configured; using session login fallback against {}", this.baseUrl);
            loginWithSession(username, password);
        }
    }

    public String getBaseUrl() {
        return baseUrl;
    }

    public boolean isUsingTokenAuth() {
        return authHeader != null;
    }

    public ObjectMapper mapper() {
        return MAPPER;
    }

    public ErpNextResponse get(String path) {
        return get(path, null);
    }

    public ErpNextResponse get(String path, Map<String, String> queryParams) {
        HttpRequest request = baseRequest(buildUri(path, queryParams), false)
                .GET()
                .build();
        return send(request);
    }

    public ErpNextResponse postJson(String path, Object body) {
        String json = toJsonString(body);
        HttpRequest request = baseRequest(buildUri(path, null), true)
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(json, StandardCharsets.UTF_8))
                .build();
        return send(request);
    }

    public ErpNextResponse putJson(String path, Object body) {
        String json = toJsonString(body);
        HttpRequest request = baseRequest(buildUri(path, null), true)
                .header("Content-Type", "application/json")
                .PUT(HttpRequest.BodyPublishers.ofString(json, StandardCharsets.UTF_8))
                .build();
        return send(request);
    }

    public ErpNextResponse delete(String path) {
        HttpRequest request = baseRequest(buildUri(path, null), true)
                .DELETE()
                .build();
        return send(request);
    }

    public ErpNextResponse createResource(String doctype, Object payload) {
        return postJson("/api/resource/" + encodePathSegment(doctype), payload);
    }

    public ErpNextResponse getResource(String doctype, String name) {
        return get("/api/resource/" + encodePathSegment(doctype) + "/" + encodePathSegment(name));
    }

    public ErpNextResponse listResources(String doctype, String filtersJson, String fieldsJson, Integer limitPageLength) {
        Map<String, String> params = new LinkedHashMap<>();
        if (filtersJson != null && !filtersJson.isBlank()) {
            params.put("filters", filtersJson);
        }
        if (fieldsJson != null && !fieldsJson.isBlank()) {
            params.put("fields", fieldsJson);
        }
        if (limitPageLength != null) {
            params.put("limit_page_length", String.valueOf(limitPageLength));
        }
        return get("/api/resource/" + encodePathSegment(doctype), params);
    }

    public ErpNextResponse putResource(String doctype, String name, Object payload) {
        return putJson("/api/resource/" + encodePathSegment(doctype) + "/" + encodePathSegment(name), payload);
    }

    public ErpNextResponse deleteResource(String doctype, String name) {
        return delete("/api/resource/" + encodePathSegment(doctype) + "/" + encodePathSegment(name));
    }

    public ErpNextResponse callMethodGet(String methodPath, Map<String, String> queryParams) {
        return get("/api/method/" + methodPath, queryParams);
    }

    public ErpNextResponse callMethodPost(String methodPath, Object payload) {
        return postJson("/api/method/" + methodPath, payload);
    }

    /** Fetches the full document via GET and submits it via /api/method/frappe.client.submit. */
    public ErpNextResponse submitDoc(String doctype, String name) {
        ErpNextResponse getResp = getResource(doctype, name);
        if (!getResp.isOk()) {
            throw new IllegalStateException("Failed to fetch " + doctype + " '" + name + "' before submit: " + getResp);
        }
        JsonNode doc = getResp.data();
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("doc", doc);
        return callMethodPost("frappe.client.submit", payload);
    }

    /** Cancels a submitted document via /api/method/frappe.client.cancel. */
    public ErpNextResponse cancelDoc(String doctype, String name) {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("doctype", doctype);
        payload.put("name", name);
        return callMethodPost("frappe.client.cancel", payload);
    }

    private void loginWithSession(String username, String password) {
        synchronized (authLock) {
            if (sessionAuthenticated) {
                return;
            }
            Map<String, String> creds = new LinkedHashMap<>();
            creds.put("usr", username == null ? "" : username);
            creds.put("pwd", password == null ? "" : password);
            String json = toJsonString(creds);

            HttpRequest loginRequest = HttpRequest.newBuilder()
                    .uri(buildUri("/api/method/login", null))
                    .timeout(timeout)
                    .header("Accept", "application/json")
                    .header("Content-Type", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(json, StandardCharsets.UTF_8))
                    .build();

            ErpNextResponse loginResponse = send(loginRequest);
            if (!loginResponse.isOk()) {
                throw new IllegalStateException(
                        "Failed to authenticate to ERPNext via /api/method/login: " + loginResponse
                                + ". Configure apiKey/apiSecret or valid username/password in config.properties.");
            }
            sessionAuthenticated = true;
            this.csrfToken = fetchCsrfTokenQuietly();
            LOG.info("Authenticated session for user '{}' (CSRF token present: {})",
                    username, csrfToken != null && !csrfToken.isBlank());
        }
    }

    private String fetchCsrfTokenQuietly() {
        for (String pagePath : new String[]{"/desk", "/app"}) {
            try {
                HttpRequest request = HttpRequest.newBuilder()
                        .uri(buildUri(pagePath, null))
                        .timeout(timeout)
                        .GET()
                        .build();
                ErpNextResponse response = send(request);
                if (!response.isOk()) {
                    continue;
                }
                String html = response.body();
                Matcher assignment = CSRF_ASSIGNMENT.matcher(html);
                if (assignment.find()) {
                    return assignment.group(1);
                }
                Matcher jsonMatch = CSRF_JSON.matcher(html);
                if (jsonMatch.find()) {
                    return jsonMatch.group(1);
                }
            } catch (Exception e) {
                LOG.debug("Could not extract CSRF token from {}: {}", pagePath, e.getMessage());
            }
        }
        return null;
    }

    private HttpRequest.Builder baseRequest(URI uri, boolean isMutation) {
        HttpRequest.Builder builder = HttpRequest.newBuilder()
                .uri(uri)
                .timeout(timeout)
                .header("Accept", "application/json");
        if (authHeader != null) {
            builder.header("Authorization", authHeader);
        } else if (isMutation && csrfToken != null && !csrfToken.isBlank()) {
            builder.header("X-Frappe-CSRF-Token", csrfToken);
        }
        return builder;
    }

    private ErpNextResponse send(HttpRequest request) {
        long startNs = System.nanoTime();
        try {
            HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
            long elapsedMs = (System.nanoTime() - startNs) / 1_000_000L;
            LOG.debug("{} {} -> HTTP {} ({} ms)", request.method(), request.uri(), response.statusCode(), elapsedMs);
            return new ErpNextResponse(response.statusCode(), response.body(), response.headers().map(), elapsedMs);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("HTTP request interrupted: " + request.method() + " " + request.uri(), e);
        } catch (IOException e) {
            throw new IllegalStateException("HTTP request failed: " + request.method() + " " + request.uri(), e);
        }
    }

    private URI buildUri(String path, Map<String, String> queryParams) {
        String normalizedPath = path.startsWith("/") ? path : "/" + path;
        StringBuilder url = new StringBuilder(baseUrl).append(normalizedPath);
        if (queryParams != null && !queryParams.isEmpty()) {
            StringJoiner joiner = new StringJoiner("&");
            for (Map.Entry<String, String> entry : queryParams.entrySet()) {
                joiner.add(encodeQueryValue(entry.getKey()) + "=" + encodeQueryValue(entry.getValue()));
            }
            url.append('?').append(joiner);
        }
        return URI.create(url.toString());
    }

    private String toJsonString(Object body) {
        if (body == null) {
            return "{}";
        }
        if (body instanceof String raw) {
            return raw;
        }
        try {
            return MAPPER.writeValueAsString(body);
        } catch (Exception e) {
            throw new IllegalStateException("Failed to serialize request body to JSON", e);
        }
    }

    public static String encodePathSegment(String value) {
        return URLEncoder.encode(value, StandardCharsets.UTF_8).replace("+", "%20");
    }

    public static String encodeQueryValue(String value) {
        return URLEncoder.encode(value == null ? "" : value, StandardCharsets.UTF_8).replace("+", "%20");
    }

    public static String escapeJson(String value) {
        return value.replace("\\", "\\\\").replace("\"", "\\\"");
    }
}
