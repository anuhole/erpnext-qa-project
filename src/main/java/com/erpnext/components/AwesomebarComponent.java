package com.erpnext.components;

import com.erpnext.config.ConfigReader;
import com.erpnext.utils.WaitUtils;
import com.microsoft.playwright.Page;
import com.microsoft.playwright.options.WaitUntilState;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Navigates directly to ERPNext doctypes and new document forms via URL
 * instead of relying on Ctrl+G / #navbar-search.
 */
public class AwesomebarComponent {
    private static final Logger log = LoggerFactory.getLogger(AwesomebarComponent.class);
    private final Page page;

    public AwesomebarComponent(Page page) {
        this.page = page;
    }

    /**
     * Opens a new document form directly via URL.
     * Example: "Sales Order" -> http://localhost:8080/app/sales-order/new-sales-order-1
     *
     * @param doctype ERPNext doctype name (e.g., "Quotation", "Sales Order", "Customer")
     */
    public void openNewDoc(String doctype) {
        String slug = toSlug(doctype);
        String url = getBaseUrl() + "/desk/" + slug + "/new-" + slug + "-1";
        log.info("Navigating directly to new doc: {}", url);
        page.navigate(url, new Page.NavigateOptions().setWaitUntil(WaitUntilState.DOMCONTENTLOADED).setTimeout(60000));
        WaitUtils.waitForNetworkIdle(page);
        WaitUtils.waitForFreezeToDisappear(page);
        page.locator(".form-layout, .page-head").first().waitFor();
    }

    /**
     * Opens the list view or desk page for a doctype directly via URL.
     * Example: "Sales Order" -> http://localhost:8080/desk/sales-order
     * If prefixed with "New ", redirects to openNewDoc().
     *
     * @param target doctype or page name (e.g., "Sales Invoice", "New Quotation")
     */
    public void searchAndOpen(String target) {
        if (target == null || target.isBlank()) {
            throw new IllegalArgumentException("Target doctype/page name cannot be null or empty.");
        }

        String trimmed = target.trim();
        if (trimmed.toLowerCase().startsWith("new ")) {
            openNewDoc(trimmed.substring(4).trim());
            return;
        }

        String slug = toSlug(trimmed);
        String url = getBaseUrl() + "/desk/" + slug;
        log.info("Navigating directly to: {}", url);
        page.navigate(url, new Page.NavigateOptions().setWaitUntil(WaitUntilState.DOMCONTENTLOADED).setTimeout(60000));
        WaitUtils.waitForNetworkIdle(page);
        WaitUtils.waitForFreezeToDisappear(page);
        page.locator(".page-head, .list-container").first().waitFor();
    }

    /**
     * Converts a doctype name like "Sales Order" into a URL slug like "sales-order".
     */
    private String toSlug(String value) {
        return value.trim()
                .toLowerCase()
                .replaceAll("\\s+", "-");
    }

    /**
     * Returns the configured base URL without a trailing slash.
     */
    private String getBaseUrl() {
        String baseUrl = ConfigReader.getBaseUrl();
        return baseUrl.endsWith("/") ? baseUrl.substring(0, baseUrl.length() - 1) : baseUrl;
    }
}