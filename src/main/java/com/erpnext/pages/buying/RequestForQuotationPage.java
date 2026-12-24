package com.erpnext.pages.buying;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;

import com.erpnext.components.AwesomebarComponent;
import com.erpnext.components.ChildTableComponent;
import com.erpnext.components.FrappeFormComponent;
import com.erpnext.config.ConfigReader;
import com.erpnext.utils.WaitUtils;
import com.microsoft.playwright.Locator;
import com.microsoft.playwright.Page;

/** Page Object for Request for Quotation and Supplier Quotation conversion. */
public class RequestForQuotationPage {
    private final Page page;
    private final AwesomebarComponent awesomebar;
    private final FrappeFormComponent form;
    private final ChildTableComponent childTable;

    public RequestForQuotationPage(Page page) {
        this.page = page;
        this.awesomebar = new AwesomebarComponent(page);
        this.form = new FrappeFormComponent(page);
        this.childTable = new ChildTableComponent(page);
    }

    public void createRfq(String supplier, String requiredByDate, String itemCode, String qty, String warehouse) {
        awesomebar.openNewDoc("Request for Quotation");
        form.setDate("schedule_date", requiredByDate);
        childTable.selectLinkInCell("suppliers", 0, "supplier", supplier);
        page.evaluate("() => { const row = window.cur_frm.doc.suppliers[0]; frappe.model.set_value(row.doctype, row.name, 'send_email', 0); }");
        childTable.selectLinkInCell("items", 0, "item_code", itemCode);
        childTable.setCellValue("items", 0, "qty", qty);
        if (warehouse != null && !warehouse.isBlank()) {
            childTable.selectLinkInCell("items", 0, "warehouse", warehouse);
        }
        form.clickSave();
    }

    public void openRfq(String rfqName) {
        String baseUrl = ConfigReader.getBaseUrl();
        if (baseUrl.endsWith("/")) {
            baseUrl = baseUrl.substring(0, baseUrl.length() - 1);
        }
        String encoded = URLEncoder.encode(rfqName, StandardCharsets.UTF_8).replace("+", "%20");
        page.navigate(baseUrl + "/app/request-for-quotation/" + encoded);
        WaitUtils.waitForNetworkIdle(page);
    }

    public void submit() {
        form.clickSubmit();
    }

    public void makeSupplierQuotationAndSubmit(String supplier, String rate) {
        form.clickCreateOption("Supplier Quotation");
        Locator dialog = page.locator(".modal-dialog:visible");
        Locator supInput = dialog.locator("input[data-fieldname='supplier']").first();
        supInput.click();
        supInput.fill(supplier);
        page.waitForTimeout(500);
        supInput.press("Enter");
        page.waitForTimeout(300);
        dialog.locator("button.btn-primary, button.btn-modal-primary").first().click();
        page.waitForURL("**/supplier-quotation/**");
        WaitUtils.waitForNetworkIdle(page);
        page.waitForFunction("() => window.cur_frm && window.cur_frm.doc && window.cur_frm.doc.items && window.cur_frm.doc.items.length > 0");
        page.evaluate("r => { const row = window.cur_frm.doc.items[0]; frappe.model.set_value(row.doctype, row.name, 'rate', Number(r)); }", rate);
        page.waitForTimeout(500);
        form.clickSave();
        form.clickSubmit();
    }

    public double getCurrentDocGrandTotal() {
        Object val = page.evaluate("() => window.cur_frm && window.cur_frm.doc ? Number(window.cur_frm.doc.grand_total || 0) : 0");
        return val instanceof Number ? ((Number) val).doubleValue() : 0.0;
    }

    public String getStatus() {
        return form.getStatusPill();
    }
}
