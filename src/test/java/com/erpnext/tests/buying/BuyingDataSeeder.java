package com.erpnext.tests.buying;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;

import com.erpnext.config.ConfigReader;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.microsoft.playwright.APIResponse;
import com.microsoft.playwright.Page;
import com.microsoft.playwright.options.RequestOptions;

/** Auto-seeds prerequisite Buying master data so tests pass on any fresh local ERPNext instance. */
public class BuyingDataSeeder {
    private static final ObjectMapper MAPPER = new ObjectMapper();
    private static final Object SEED_LOCK = new Object();
    private final Page page;

    public BuyingDataSeeder(Page page) {
        this.page = page;
    }

    public String ensureSupplier(String name, String group, String type) {
        synchronized (SEED_LOCK) {
            JsonNode existing = queryFirst("Supplier", "[[\"supplier_name\",\"=\",\"" + esc(name) + "\"]]", "[\"name\"]");
            if (existing != null) return existing.path("name").asText(name);

            Map<String, Object> body = new LinkedHashMap<>();
            body.put("supplier_name", name);
            body.put("supplier_type", type);
            body.put("supplier_group", resolveLeaf("Supplier Group", group));
            try {
                return post("Supplier", body).path("name").asText(name);
            } catch (IllegalStateException e) {
                if (isDuplicateError(e)) return name;
                throw e;
            }
        }
    }

    public String ensureItem(String itemCode, String itemName, String itemGroup, String uom) {
        synchronized (SEED_LOCK) {
            JsonNode existing = queryFirst("Item", "[[\"item_code\",\"=\",\"" + esc(itemCode) + "\"]]", "[\"name\"]");
            if (existing != null) return existing.path("name").asText(itemCode);

            Map<String, Object> body = new LinkedHashMap<>();
            body.put("item_code", itemCode);
            body.put("item_name", itemName + " (" + itemCode + ")");
            body.put("item_group", resolveLeaf("Item Group", itemGroup));
            body.put("stock_uom", uom != null ? uom : "Nos");
            body.put("is_stock_item", 1);
            body.put("is_purchase_item", 1);
            try {
                return post("Item", body).path("name").asText(itemCode);
            } catch (IllegalStateException e) {
                if (isDuplicateError(e)) return itemCode;
                throw e;
            }
        }
    }

    public String findDefaultWarehouse() {
        try {
            APIResponse res = page.request().get(baseUrl() + "/api/resource/Global%20Defaults/Global%20Defaults");
            String company = MAPPER.readTree(res.text()).path("data").path("default_company").asText();
            // Prefer "Stores - ..." first
            JsonNode stores = queryFirst("Warehouse",
                    "[[\"is_group\",\"=\",0],[\"disabled\",\"=\",0],[\"company\",\"=\",\"" + esc(company) + "\"],[\"warehouse_name\",\"=\",\"Stores\"]]",
                    "[\"name\"]");
            if (stores != null) return stores.path("name").asText();

            JsonNode wh = queryFirst("Warehouse",
                    "[[\"is_group\",\"=\",0],[\"disabled\",\"=\",0],[\"company\",\"=\",\"" + esc(company) + "\"]]",
                    "[\"name\"]");
            if (wh != null) return wh.path("name").asText();
        } catch (Exception ignored) {}
        throw new IllegalStateException("No active Warehouse found. Complete ERPNext Setup Wizard first.");
    }

    public String resolveModeOfPayment(String preferred, String fallback) {
        JsonNode p = queryFirst("Mode of Payment", "[[\"name\",\"=\",\"" + esc(preferred) + "\"],[\"enabled\",\"=\",1]]", "[\"name\"]");
        if (p != null) return p.path("name").asText();
        JsonNode f = queryFirst("Mode of Payment", "[[\"name\",\"=\",\"" + esc(fallback) + "\"],[\"enabled\",\"=\",1]]", "[\"name\"]");
        if (f != null) return f.path("name").asText();
        JsonNode any = queryFirst("Mode of Payment", "[[\"enabled\",\"=\",1]]", "[\"name\"]");
        return any != null ? any.path("name").asText() : preferred;
    }

    public String resolveLeaf(String doctype, String preferred) {
        JsonNode p = queryFirst(doctype, "[[\"name\",\"=\",\"" + esc(preferred) + "\"],[\"is_group\",\"=\",0]]", "[\"name\"]");
        if (p != null) return p.path("name").asText();
        JsonNode any = queryFirst(doctype, "[[\"is_group\",\"=\",0]]", "[\"name\"]");
        return any != null ? any.path("name").asText() : preferred;
    }

    public JsonNode queryFirst(String doctype, String filtersJson, String fieldsJson) {
        try {
            String url = baseUrl() + "/api/resource/" + enc(doctype)
                    + "?filters=" + enc(filtersJson) + "&fields=" + enc(fieldsJson) + "&limit_page_length=1";
            APIResponse res = page.request().get(url);
            if (!res.ok()) return null;
            JsonNode data = MAPPER.readTree(res.text()).path("data");
            return data.isArray() && data.size() > 0 ? data.get(0) : null;
        } catch (Exception e) {
            return null;
        }
    }

    public JsonNode post(String doctype, Map<String, Object> payload) {
        try {
            RequestOptions opts = RequestOptions.create()
                    .setHeader("Accept", "application/json")
                    .setHeader("Content-Type", "application/json")
                    .setData(MAPPER.writeValueAsString(payload));
            Object csrf = page.evaluate("() => window.frappe?.csrf_token || ''");
            if (csrf != null && !csrf.toString().isBlank()) {
                opts.setHeader("X-Frappe-CSRF-Token", csrf.toString());
            }
            APIResponse res = page.request().post(baseUrl() + "/api/resource/" + enc(doctype), opts);
            if (!res.ok()) throw new IllegalStateException("POST " + doctype + " failed: " + res.text());
            return MAPPER.readTree(res.text()).path("data");
        } catch (IllegalStateException e) {
            throw e;
        } catch (Exception e) {
            throw new IllegalStateException("API POST failed for " + doctype, e);
        }
    }

    private boolean isDuplicateError(Throwable t) {
        while (t != null) {
            if (t.getMessage() != null && t.getMessage().contains("DuplicateEntryError")) {
                return true;
            }
            t = t.getCause();
        }
        return false;
    }

    private String baseUrl() {
        String u = ConfigReader.getBaseUrl();
        return u.endsWith("/") ? u.substring(0, u.length() - 1) : u;
    }

    private String enc(String s) { return URLEncoder.encode(s, StandardCharsets.UTF_8).replace("+", "%20"); }
    private String esc(String s) { return s.replace("\\", "\\\\").replace("\"", "\\\""); }
}
