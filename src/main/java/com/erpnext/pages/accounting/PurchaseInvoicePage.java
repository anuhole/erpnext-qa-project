package com.erpnext.pages.accounting;

import com.erpnext.components.*;
import com.erpnext.config.ConfigReader;
import com.erpnext.utils.WaitUtils;
import com.microsoft.playwright.Page;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;

/** Page Object for Purchase Invoice. */
public class PurchaseInvoicePage {
    private final Page page;
    private final AwesomebarComponent awesomebar;
    private final FrappeFormComponent form;
    private final ChildTableComponent childTable;

    public PurchaseInvoicePage(Page page) {
        this.page = page;
        awesomebar = new AwesomebarComponent(page);
        form = new FrappeFormComponent(page);
        childTable = new ChildTableComponent(page);
    }

    public void createInvoice(String supplier, String itemCode, String qty, String rate) {
        createInvoice(supplier, null, null, itemCode, qty, rate);
    }

    public void createInvoice(String supplier, String postingDate, String dueDate,
                              String itemCode, String qty, String rate) {
        awesomebar.openNewDoc("Purchase Invoice");
        form.selectLinkField("supplier", supplier);
        if (postingDate != null && !postingDate.isBlank()) {
            form.setCheckbox("set_posting_time", true);
            WaitUtils.waitForAjax(page);
            form.setDate("posting_date", postingDate);
        }
        if (dueDate != null && !dueDate.isBlank()) {
            form.setDate("due_date", dueDate);
        }
        childTable.selectLinkInCell("items", 0, "item_code", itemCode);
        childTable.setCellValue("items", 0, "qty", qty);
        if (rate != null && !rate.isBlank()) {
            childTable.setCellValue("items", 0, "rate", rate);
        }
        form.clickSave();
    }

    public void attemptCreateWithoutSupplier(String itemCode, String qty, String rate) {
        awesomebar.openNewDoc("Purchase Invoice");
        childTable.selectLinkInCell("items", 0, "item_code", itemCode);
        childTable.setCellValue("items", 0, "qty", qty);
        if (rate != null && !rate.isBlank()) {
            childTable.setCellValue("items", 0, "rate", rate);
        }
        form.attemptSave();
        form.waitForSaveOrErrorDialog();
    }

    public void openInvoice(String invoiceName) {
        String baseUrl = ConfigReader.getBaseUrl();
        if (baseUrl.endsWith("/")) {
            baseUrl = baseUrl.substring(0, baseUrl.length() - 1);
        }
        String url = baseUrl + "/desk/purchase-invoice/" + encode(invoiceName);
        page.navigate(url);
        WaitUtils.waitForNetworkIdle(page);
        WaitUtils.waitForFreezeToDisappear(page);
        WaitUtils.waitForAjax(page);
        page.locator(".form-layout, .page-head").first().waitFor();
    }

    public void reloadCurrentInvoice() {
        page.reload();
        WaitUtils.waitForNetworkIdle(page);
        WaitUtils.waitForFreezeToDisappear(page);
        WaitUtils.waitForAjax(page);
        page.locator(".form-layout, .page-head").first().waitFor();
    }

    public void submitInvoice() {
        if (form.isPrimaryActionText("Save")) {
            form.clickSave();
        }
        form.clickSubmit();
    }

    public void createPaymentFromInvoice() { form.clickCreateOption("Payment"); }
    public String getStatus() { return form.getStatusPill(); }
    public double getGrandTotalValue() { return getDocDouble("grand_total"); }
    public double getOutstandingAmountValue() { return getDocDouble("outstanding_amount"); }
    public String getErrorDialogText() { return form.getErrorDialogText(); }

    public String getDocumentName() {
        Object name = page.evaluate("() => window.cur_frm && window.cur_frm.doc ? window.cur_frm.doc.name : ''");
        return name == null ? "" : name.toString().trim();
    }

    public String getPostingDate() {
        Object date = page.evaluate("() => window.cur_frm && window.cur_frm.doc ? (window.cur_frm.doc.posting_date || '') : ''");
        return date == null ? "" : date.toString().trim();
    }

    private double getDocDouble(String fieldname) {
        Object val = page.evaluate(
                "fn => window.cur_frm && window.cur_frm.doc && window.cur_frm.doc[fn] != null ? Number(window.cur_frm.doc[fn]) : 0",
                fieldname);
        return val instanceof Number ? ((Number) val).doubleValue() : 0.0;
    }

    private String encode(String value) {
        return URLEncoder.encode(value, StandardCharsets.UTF_8).replace("+", "%20");
    }
}
