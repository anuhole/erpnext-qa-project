package com.erpnext.api;

import com.erpnext.config.ConfigReader;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.microsoft.playwright.*;
import com.microsoft.playwright.options.RequestOptions;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;

/** Frappe REST API client for test data setup and teardown. */
public class FrappeApiClient {
    private static final Logger LOG = LoggerFactory.getLogger(FrappeApiClient.class);
    private static final ObjectMapper MAPPER = new ObjectMapper();
    private final APIRequestContext request;

    public FrappeApiClient(Playwright playwright) {
        Map<String, String> headers = new HashMap<>();
        headers.put("Content-Type", "application/json");
        headers.put("Accept", "application/json");
        String apiKey = ConfigReader.get("apiKey");
        String apiSecret = ConfigReader.get("apiSecret");
        if (apiKey != null && !apiKey.isBlank() && apiSecret != null && !apiSecret.isBlank()) {
            headers.put("Authorization", "token " + apiKey + ":" + apiSecret);
        }
        request = playwright.request().newContext(new APIRequest.NewContextOptions()
                .setBaseURL(ConfigReader.getBaseUrl()).setExtraHTTPHeaders(headers));
    }

    public void login(String username, String password) {
        Map<String, String> body = new HashMap<>();
        body.put("usr", username);
        body.put("pwd", password);
        APIResponse response = request.post("/api/method/login", RequestOptions.create().setData(body));
        if (!response.ok()) throw new IllegalStateException("API login failed: " + response.status() + " " + response.text());
        LOG.info("API client authenticated as {}", username);
    }

    public JsonNode createDoc(String doctype, Map<String, Object> data) {
        APIResponse response = request.post("/api/resource/" + encode(doctype), RequestOptions.create().setData(data));
        if (!response.ok()) throw new IllegalStateException("createDoc failed for " + doctype + ": " + response.status() + " " + response.text());
        return parseJson(response.text()).path("data");
    }

    public JsonNode getDoc(String doctype, String name) {
        String url = "/api/resource/" + encode(doctype) + "/" + encode(name);
        APIResponse response = request.get(url);
        if (!response.ok()) throw new IllegalStateException("getDoc failed for " + doctype + "/" + name + ": " + response.status());
        return parseJson(response.text()).path("data");
    }

    public boolean exists(String doctype, String name) {
        return request.get("/api/resource/" + encode(doctype) + "/" + encode(name)).ok();
    }

    public void deleteDoc(String doctype, String name) {
        String url = "/api/resource/" + encode(doctype) + "/" + encode(name);
        APIResponse response = request.delete(url);
        if (!response.ok()) throw new IllegalStateException("deleteDoc failed for " + doctype + "/" + name + ": " + response.status() + " " + response.text());
        LOG.info("DELETE {} -> status {}", url, response.status());
    }

    public void cancelAndDelete(String doctype, String name) {
        if (!exists(doctype, name)) return;
        JsonNode doc = getDoc(doctype, name);
        if (doc.path("docstatus").asInt() == 1) {
            APIResponse response = request.put("/api/resource/" + encode(doctype) + "/" + encode(name),
                    RequestOptions.create().setData(Map.of("docstatus", 2)));
            if (!response.ok()) throw new IllegalStateException("Cancel failed for " + doctype + "/" + name + ": " + response.status() + " " + response.text());
        }
        deleteDoc(doctype, name);
    }

    public void dispose() { request.dispose(); }

    private String encode(String value) { return URLEncoder.encode(value, StandardCharsets.UTF_8).replace("+", "%20"); }
    private JsonNode parseJson(String text) {
        try {
            return MAPPER.readTree(text);
        } catch (Exception e) {
            throw new IllegalStateException("Failed to parse JSON response", e);
        }
    }
}
