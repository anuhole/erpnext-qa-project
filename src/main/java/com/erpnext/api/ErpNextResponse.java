package com.erpnext.api;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.MissingNode;

import java.util.List;
import java.util.Map;

/** Immutable HTTP response wrapper for ERPNext REST API calls. */
public final class ErpNextResponse {
    private static final ObjectMapper MAPPER = new ObjectMapper();

    private final int statusCode;
    private final String body;
    private final Map<String, List<String>> headers;
    private final long elapsedMs;
    private JsonNode parsedJson;
    private boolean parseAttempted;

    public ErpNextResponse(int statusCode, String body, Map<String, List<String>> headers, long elapsedMs) {
        this.statusCode = statusCode;
        this.body = body == null ? "" : body;
        this.headers = headers == null ? Map.of() : headers;
        this.elapsedMs = elapsedMs;
    }

    public int statusCode() {
        return statusCode;
    }

    public boolean isOk() {
        return statusCode >= 200 && statusCode < 300;
    }

    public String body() {
        return body;
    }

    public Map<String, List<String>> headers() {
        return headers;
    }

    public long elapsedMs() {
        return elapsedMs;
    }

    public JsonNode json() {
        if (!parseAttempted) {
            parseAttempted = true;
            try {
                if (!body.isBlank()) {
                    parsedJson = MAPPER.readTree(body);
                }
            } catch (Exception e) {
                throw new IllegalStateException(
                        "Expected JSON response (HTTP " + statusCode + ") but failed to parse body: " + snippet(), e);
            }
        }
        return parsedJson == null ? MissingNode.getInstance() : parsedJson;
    }

    public JsonNode data() {
        return json().path("data");
    }

    public JsonNode message() {
        return json().path("message");
    }

    public String errorText() {
        StringBuilder sb = new StringBuilder();
        try {
            JsonNode root = json();
            appendIfText(sb, root.path("exception"));
            appendIfText(sb, root.path("exc_type"));
            appendIfText(sb, root.path("_server_messages"));
            appendIfText(sb, root.path("message"));
        } catch (Exception ignored) {
            // Non-JSON response body; fall back to raw text.
        }
        if (sb.length() == 0) {
            sb.append(body);
        }
        return sb.toString();
    }

    public boolean containsAnyIgnoreCase(String... fragments) {
        String haystack = (errorText() + " " + body).toLowerCase();
        for (String fragment : fragments) {
            if (fragment != null && haystack.contains(fragment.toLowerCase())) {
                return true;
            }
        }
        return false;
    }

    public String snippet() {
        if (body.length() <= 500) {
            return body;
        }
        return body.substring(0, 500) + "...";
    }

    private static void appendIfText(StringBuilder sb, JsonNode node) {
        if (node != null && !node.isMissingNode() && !node.isNull()) {
            String value = node.isTextual() ? node.asText() : node.toString();
            if (!value.isBlank()) {
                if (sb.length() > 0) sb.append(" | ");
                sb.append(value);
            }
        }
    }

    @Override
    public String toString() {
        return "HTTP " + statusCode + " (" + elapsedMs + " ms): " + snippet();
    }
}
