package com.erpnext.tests.api;

import com.erpnext.api.ErpNextApiClient;
import com.erpnext.api.ErpNextResponse;
import com.erpnext.config.ConfigReader;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.testng.Assert;
import org.testng.annotations.BeforeClass;
import org.testng.annotations.BeforeSuite;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Shared fixture and helper methods for ERPNext REST API TestNG suites. */
public abstract class BaseApiTest {
    protected static final Logger LOG = LoggerFactory.getLogger(BaseApiTest.class);
    protected static final double AMOUNT_DELTA = 0.01;
    protected static final double QTY_DELTA = 0.001;

    private static final Object CLIENT_LOCK = new Object();
    private static final Object COMPANY_LOCK = new Object();
    private static final Object MASTER_LOCK = new Object();

    private static volatile ErpNextApiClient sharedClient;
    private static volatile CompanyInfo cachedCompany;

    protected String company;
    protected String companyAbbr;
    protected String companyCurrency;
    protected String today;
    protected String futureDate;
    protected String pastDate;
    protected String runId;

    @BeforeSuite(alwaysRun = true)
    public void beforeApiSuite() {
        ConfigReader.load();
        api();
        LOG.info("API test suite started against {} (tokenAuth={})",
                api().getBaseUrl(), api().isUsingTokenAuth());
    }

    @BeforeClass(alwaysRun = true)
    public void setUpApiContext() {
        ConfigReader.load();
        CompanyInfo info = resolveDefaultCompany();
        this.company = info.name;
        this.companyAbbr = info.abbr;
        this.companyCurrency = info.defaultCurrency;
        LocalDate now = LocalDate.now();
        this.today = now.toString();
        this.futureDate = now.plusDays(14).toString();
        this.pastDate = now.minusDays(14).toString();
        this.runId = String.valueOf(System.currentTimeMillis());
    }

    protected static ErpNextApiClient api() {
        if (sharedClient == null) {
            synchronized (CLIENT_LOCK) {
                if (sharedClient == null) {
                    sharedClient = new ErpNextApiClient();
                }
            }
        }
        return sharedClient;
    }

    protected CompanyInfo resolveDefaultCompany() {
        if (cachedCompany != null) {
            return cachedCompany;
        }
        synchronized (COMPANY_LOCK) {
            if (cachedCompany != null) {
                return cachedCompany;
            }
            String companyName = null;
            ErpNextResponse globalDefaults = api().getResource("Global Defaults", "Global Defaults");
            if (globalDefaults.isOk()) {
                companyName = textOrNull(globalDefaults.data().path("default_company"));
            }
            if (companyName == null) {
                ErpNextResponse listResp = api().listResources(
                        "Company", null, "[\"name\",\"abbr\",\"default_currency\"]", 1);
                Assert.assertTrue(listResp.isOk(), "Failed to list Company records: " + listResp);
                JsonNode data = listResp.data();
                Assert.assertTrue(data.isArray() && !data.isEmpty(),
                        "No Company found in ERPNext. Response: " + listResp);
                JsonNode first = data.get(0);
                cachedCompany = new CompanyInfo(
                        first.path("name").asText(),
                        first.path("abbr").asText(),
                        first.path("default_currency").asText("INR")
                );
                return cachedCompany;
            }

            ErpNextResponse companyResp = api().getResource("Company", companyName);
            Assert.assertTrue(companyResp.isOk(),
                    "Failed to fetch Company '" + companyName + "': " + companyResp);
            JsonNode doc = companyResp.data();
            cachedCompany = new CompanyInfo(
                    doc.path("name").asText(companyName),
                    doc.path("abbr").asText(),
                    doc.path("default_currency").asText("INR")
            );
            LOG.info("Resolved default Company='{}', abbr='{}', currency='{}'",
                    cachedCompany.name, cachedCompany.abbr, cachedCompany.defaultCurrency);
            return cachedCompany;
        }
    }

    protected String ensureCustomer(String customerName) {
        synchronized (MASTER_LOCK) {
            JsonNode existing = queryFirst("Customer",
                    singleFilter("customer_name", customerName), "[\"name\",\"disabled\"]");
            if (existing == null) {
                existing = queryFirst("Customer",
                        singleFilter("name", customerName), "[\"name\",\"disabled\"]");
            }
            if (existing != null) {
                if (existing.path("disabled").asInt(0) == 1) {
                    throw new IllegalStateException("Customer '" + customerName + "' exists but is disabled.");
                }
                return existing.path("name").asText(customerName);
            }

            Map<String, Object> payload = new LinkedHashMap<>();
            payload.put("customer_name", customerName);
            payload.put("customer_type", "Company");
            String customerGroup = findFirstLeafName("Customer Group");
            if (customerGroup != null) {
                payload.put("customer_group", customerGroup);
            }
            String territory = findFirstLeafName("Territory");
            if (territory != null) {
                payload.put("territory", territory);
            }
            ErpNextResponse created = api().createResource("Customer", payload);
            Assert.assertTrue(created.isOk(),
                    "Failed to create prerequisite Customer '" + customerName + "': " + created);
            return created.data().path("name").asText(customerName);
        }
    }

    protected String ensureSupplier(String supplierName) {
        synchronized (MASTER_LOCK) {
            JsonNode existing = queryFirst("Supplier",
                    singleFilter("supplier_name", supplierName), "[\"name\",\"disabled\"]");
            if (existing == null) {
                existing = queryFirst("Supplier",
                        singleFilter("name", supplierName), "[\"name\",\"disabled\"]");
            }
            if (existing != null) {
                if (existing.path("disabled").asInt(0) == 1) {
                    throw new IllegalStateException("Supplier '" + supplierName + "' exists but is disabled.");
                }
                return existing.path("name").asText(supplierName);
            }

            Map<String, Object> payload = new LinkedHashMap<>();
            payload.put("supplier_name", supplierName);
            payload.put("supplier_type", "Company");
            String supplierGroup = resolveSupplierGroup();
            if (supplierGroup != null) {
                payload.put("supplier_group", supplierGroup);
            }
            ErpNextResponse created = api().createResource("Supplier", payload);
            Assert.assertTrue(created.isOk(),
                    "Failed to create prerequisite Supplier '" + supplierName + "': " + created);
            return created.data().path("name").asText(supplierName);
        }
    }

    protected String resolveSupplierGroup() {
        JsonNode allGroup = queryFirst("Supplier Group",
                "[[\"name\",\"=\",\"All Supplier Groups\"],[\"is_group\",\"=\",0]]", "[\"name\"]");
        if (allGroup != null) {
            return allGroup.path("name").asText();
        }
        return findFirstLeafName("Supplier Group");
    }

    protected String ensureItem(String itemCode, String itemName, boolean isStockItem) {
        synchronized (MASTER_LOCK) {
            JsonNode existing = queryFirst("Item",
                    singleFilter("item_code", itemCode), "[\"name\",\"disabled\",\"is_stock_item\"]");
            if (existing == null) {
                existing = queryFirst("Item",
                        singleFilter("name", itemCode), "[\"name\",\"disabled\",\"is_stock_item\"]");
            }
            if (existing != null) {
                if (existing.path("disabled").asInt(0) == 1) {
                    throw new IllegalStateException("Item '" + itemCode + "' exists but is disabled.");
                }
                return existing.path("name").asText(itemCode);
            }

            Map<String, Object> payload = new LinkedHashMap<>();
            payload.put("item_code", itemCode);
            payload.put("item_name", itemName);
            payload.put("item_group", resolveItemGroup(isStockItem ? "Products" : "Services"));
            payload.put("stock_uom", resolveUom("Nos"));
            payload.put("is_stock_item", isStockItem ? 1 : 0);

            ErpNextResponse created = api().createResource("Item", payload);
            Assert.assertTrue(created.isOk(),
                    "Failed to create prerequisite Item '" + itemCode + "': " + created);
            return created.data().path("name").asText(itemCode);
        }
    }

    protected String resolveItemGroup(String preferred) {
        JsonNode pref = queryFirst("Item Group",
                singleFilter("name", preferred), "[\"name\",\"is_group\"]");
        if (pref != null && pref.path("is_group").asInt(0) == 0) {
            return pref.path("name").asText();
        }
        String leaf = findFirstLeafName("Item Group");
        return leaf != null ? leaf : preferred;
    }

    protected String resolveUom(String preferred) {
        JsonNode existing = queryFirst("UOM", singleFilter("name", preferred), "[\"name\"]");
        if (existing != null) {
            return existing.path("name").asText();
        }
        ErpNextResponse listResp = api().listResources("UOM", null, "[\"name\"]", 1);
        if (listResp.isOk() && listResp.data().isArray() && !listResp.data().isEmpty()) {
            return listResp.data().get(0).path("name").asText(preferred);
        }
        return preferred;
    }

    protected String findParentWarehouse() {
        JsonNode preferred = findWarehouseByName("All Warehouses", true);
        if (preferred != null) {
            return preferred.path("name").asText();
        }
        String filters = "[[\"company\",\"=\",\"" + ErpNextApiClient.escapeJson(company)
                + "\"],[\"is_group\",\"=\",1]]";
        JsonNode firstGroup = queryFirst("Warehouse", filters, "[\"name\"]");
        return firstGroup == null ? null : firstGroup.path("name").asText(null);
    }

    protected JsonNode findWarehouseByName(String warehouseName, boolean isGroup) {
        String filters = "[[\"company\",\"=\",\"" + ErpNextApiClient.escapeJson(company)
                + "\"],[\"warehouse_name\",\"=\",\"" + ErpNextApiClient.escapeJson(warehouseName)
                + "\"],[\"is_group\",\"=\"," + (isGroup ? 1 : 0) + "]]";
        return queryFirst("Warehouse", filters, "[\"name\",\"warehouse_name\",\"is_group\"]");
    }

    protected List<String> listLeafWarehouses(int limit) {
        String filters = "[[\"company\",\"=\",\"" + ErpNextApiClient.escapeJson(company)
                + "\"],[\"is_group\",\"=\",0],[\"disabled\",\"=\",0]]";
        ErpNextResponse resp = api().listResources("Warehouse", filters, "[\"name\"]", limit);
        Assert.assertTrue(resp.isOk(), "Failed to list leaf warehouses for " + company + ": " + resp);
        List<String> names = new ArrayList<>();
        if (resp.data().isArray()) {
            for (JsonNode row : resp.data()) {
                names.add(row.path("name").asText());
            }
        }
        return names;
    }

    protected String getOrCreateLeafWarehouse(String excludeWarehouse, String fallbackPrefix) {
        for (String wh : listLeafWarehouses(20)) {
            if (excludeWarehouse == null || !excludeWarehouse.equals(wh)) {
                return wh;
            }
        }
        String whName = fallbackPrefix + " " + runId;
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("warehouse_name", whName);
        payload.put("company", company);
        String parentWarehouse = findParentWarehouse();
        if (parentWarehouse != null) {
            payload.put("parent_warehouse", parentWarehouse);
        }
        ErpNextResponse created = api().createResource("Warehouse", payload);
        Assert.assertTrue(created.isOk(), "Failed to create leaf warehouse '" + whName + "': " + created);
        return created.data().path("name").asText();
    }

    protected String findAccountName(String baseName, boolean isGroup) {
        int groupFlag = isGroup ? 1 : 0;
        String exactFilters = "[[\"company\",\"=\",\"" + ErpNextApiClient.escapeJson(company)
                + "\"],[\"account_name\",\"=\",\"" + ErpNextApiClient.escapeJson(baseName)
                + "\"],[\"is_group\",\"=\"," + groupFlag + "]]";
        JsonNode exact = queryFirst("Account", exactFilters, "[\"name\",\"account_type\",\"is_group\"]");
        if (exact != null) {
            return exact.path("name").asText(null);
        }
        String likeFilters = "[[\"company\",\"=\",\"" + ErpNextApiClient.escapeJson(company)
                + "\"],[\"name\",\"like\",\"%" + ErpNextApiClient.escapeJson(baseName)
                + "%\"],[\"is_group\",\"=\"," + groupFlag + "]]";
        JsonNode like = queryFirst("Account", likeFilters, "[\"name\",\"account_type\",\"is_group\"]");
        return like == null ? null : like.path("name").asText(null);
    }

    protected String findFirstAccountByType(String accountType, boolean isGroup) {
        String filters = "[[\"company\",\"=\",\"" + ErpNextApiClient.escapeJson(company)
                + "\"],[\"account_type\",\"=\",\"" + ErpNextApiClient.escapeJson(accountType)
                + "\"],[\"is_group\",\"=\"," + (isGroup ? 1 : 0) + "],[\"disabled\",\"=\",0]]";
        JsonNode doc = queryFirst("Account", filters, "[\"name\"]");
        return doc == null ? null : doc.path("name").asText(null);
    }

    protected String findFirstAccountByRootType(String rootType, boolean isGroup) {
        String filters = "[[\"company\",\"=\",\"" + ErpNextApiClient.escapeJson(company)
                + "\"],[\"root_type\",\"=\",\"" + ErpNextApiClient.escapeJson(rootType)
                + "\"],[\"is_group\",\"=\"," + (isGroup ? 1 : 0) + "],[\"disabled\",\"=\",0]]";
        JsonNode doc = queryFirst("Account", filters, "[\"name\"]");
        return doc == null ? null : doc.path("name").asText(null);
    }

    protected String findFirstLeafName(String doctype) {
        JsonNode doc = queryFirst(doctype, "[[\"is_group\",\"=\",0]]", "[\"name\"]");
        return doc == null ? null : doc.path("name").asText(null);
    }

    protected JsonNode queryFirst(String doctype, String filtersJson, String fieldsJson) {
        ErpNextResponse resp = api().listResources(doctype, filtersJson, fieldsJson, 1);
        Assert.assertTrue(resp.isOk(),
                "Lookup failed for " + doctype + " (filters=" + filtersJson + "): " + resp);
        JsonNode data = resp.data();
        return data.isArray() && !data.isEmpty() ? data.get(0) : null;
    }

    protected String singleFilter(String field, String value) {
        return "[[\"" + ErpNextApiClient.escapeJson(field) + "\",\"=\",\""
                + ErpNextApiClient.escapeJson(value) + "\"]]";
    }

    protected ErpNextResponse seedStockReceipt(String itemCode, String warehouse, double qty, double basicRate) {
        Map<String, Object> itemRow = new LinkedHashMap<>();
        itemRow.put("item_code", itemCode);
        itemRow.put("t_warehouse", warehouse);
        itemRow.put("qty", qty);
        itemRow.put("basic_rate", basicRate);

        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("stock_entry_type", "Material Receipt");
        payload.put("company", company);
        payload.put("posting_date", today);
        payload.put("items", List.of(itemRow));

        ErpNextResponse createResp = api().createResource("Stock Entry", payload);
        Assert.assertTrue(createResp.isOk(), "Failed to create seed Material Receipt: " + createResp);
        String name = createResp.data().path("name").asText();
        ErpNextResponse submitResp = api().submitDoc("Stock Entry", name);
        Assert.assertTrue(submitResp.isOk(), "Failed to submit seed Material Receipt '" + name + "': " + submitResp);
        return submitResp;
    }

    protected double getStockBalance(String itemCode, String warehouse) {
        Map<String, String> params = new LinkedHashMap<>();
        params.put("item_code", itemCode);
        params.put("warehouse", warehouse);
        ErpNextResponse resp = api().callMethodGet("erpnext.stock.utils.get_stock_balance", params);
        assertStatus(resp, 200, "get_stock_balance for " + itemCode + " @ " + warehouse);
        JsonNode message = resp.message();
        if (message.isMissingNode() || message.isNull()) {
            return 0.0;
        }
        return parseDouble(message);
    }

    protected void removeNullName(ObjectNode docNode) {
        JsonNode nameNode = docNode.get("name");
        if (nameNode != null && (nameNode.isNull() || nameNode.asText("").isBlank())) {
            docNode.remove("name");
        }
    }

    protected void deleteQuietly(String doctype, String name) {
        if (name == null || name.isBlank()) {
            return;
        }
        try {
            ErpNextResponse resp = api().deleteResource(doctype, name);
            if (resp.isOk()) {
                LOG.debug("Deleted {} '{}'", doctype, name);
            } else {
                LOG.debug("Could not delete {} '{}' (HTTP {}): {}", doctype, name, resp.statusCode(), resp.errorText());
            }
        } catch (Exception e) {
            LOG.debug("Cleanup exception deleting {} '{}': {}", doctype, name, e.getMessage());
        }
    }

    protected void cancelQuietly(String doctype, String name) {
        if (name == null || name.isBlank()) {
            return;
        }
        try {
            ErpNextResponse resp = api().cancelDoc(doctype, name);
            if (resp.isOk()) {
                LOG.debug("Cancelled {} '{}'", doctype, name);
            } else {
                LOG.debug("Could not cancel {} '{}' (HTTP {}): {}", doctype, name, resp.statusCode(), resp.errorText());
            }
        } catch (Exception e) {
            LOG.debug("Cleanup exception cancelling {} '{}': {}", doctype, name, e.getMessage());
        }
    }

    protected void assertStatus(ErpNextResponse response, int expectedStatus, String tcId) {
        Assert.assertEquals(response.statusCode(), expectedStatus,
                tcId + ": Expected HTTP " + expectedStatus + " but got " + response);
    }

    protected void assertStatusIn(ErpNextResponse response, String tcId, int... expectedStatuses) {
        int actual = response.statusCode();
        for (int expected : expectedStatuses) {
            if (actual == expected) {
                return;
            }
        }
        Assert.fail(tcId + ": Expected HTTP status in " + Arrays.toString(expectedStatuses)
                + " but got " + response);
    }

    protected void assertErrorMentions(ErpNextResponse response, String tcId, String... fragments) {
        Assert.assertTrue(response.containsAnyIgnoreCase(fragments),
                tcId + ": Expected error message to mention one of " + Arrays.toString(fragments)
                        + " but got: " + response.errorText());
    }

    protected double parseDouble(JsonNode node) {
        if (node == null || node.isMissingNode() || node.isNull()) {
            return 0.0;
        }
        if (node.isNumber()) {
            return node.asDouble();
        }
        String text = node.asText("").trim();
        return text.isEmpty() ? 0.0 : Double.parseDouble(text);
    }

    private String textOrNull(JsonNode node) {
        if (node == null || node.isMissingNode() || node.isNull()) {
            return null;
        }
        String text = node.asText("").trim();
        return text.isEmpty() ? null : text;
    }

    protected static final class CompanyInfo {
        final String name;
        final String abbr;
        final String defaultCurrency;

        CompanyInfo(String name, String abbr, String defaultCurrency) {
            this.name = name;
            this.abbr = abbr;
            this.defaultCurrency = defaultCurrency;
        }
    }
}
