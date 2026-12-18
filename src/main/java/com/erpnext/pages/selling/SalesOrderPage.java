package com.erpnext.pages.selling;

import com.erpnext.components.*;
import com.microsoft.playwright.Page;

/** Page Object for Sales Order. */
public class SalesOrderPage {
    private final Page page;
    private final AwesomebarComponent awesomebar;
    private final FrappeFormComponent form;
    private final ChildTableComponent childTable;
    public SalesOrderPage(Page page) {
        this.page = page;
        awesomebar = new AwesomebarComponent(page);
        form = new FrappeFormComponent(page);
        childTable = new ChildTableComponent(page);
    }
    public void createOrder(String customer, String deliveryDate, String itemCode, String qty, String rate) {
        awesomebar.openNewDoc("Sales Order");
        form.selectLinkField("customer", customer);
        form.setDate("delivery_date", deliveryDate);
        childTable.selectLinkInCell("items", 0, "item_code", itemCode);
        childTable.setCellValue("items", 0, "qty", qty);
        if (rate != null && !rate.isBlank()) childTable.setCellValue("items", 0, "rate", rate);
        form.clickSave();
    }
    public void setDeliveryDateAndSave(String date) { form.setDate("delivery_date", date); form.clickSave(); }
    public void submit() { form.clickSubmit(); }
    public void makeDeliveryNote() { form.clickCreateOption("Delivery Note"); }
    public void makeSalesInvoice() { form.clickCreateOption("Sales Invoice"); }
    public String getStatus() { return form.getStatusPill(); }

    public void openNewSalesOrderForm() {
        awesomebar.openNewDoc("Sales Order");
    }

    public long openNewSalesOrderFormAndMeasureLoadTime() {
        long start = System.currentTimeMillis();
        openNewSalesOrderForm();
        page.locator(".page-head .page-title .es-breadcrumbs__item[aria-current='page'] .es-breadcrumbs__label, .page-head .page-title .es-breadcrumbs__label:visible, .title-text").first().waitFor();
        return System.currentTimeMillis() - start;
    }

    public void attemptSaveWithoutCustomer(String deliveryDate, String itemCode, String qty) {
        openNewSalesOrderForm();
        form.setDate("delivery_date", deliveryDate);
        childTable.selectLinkInCell("items", 0, "item_code", itemCode);
        childTable.setCellValue("items", 0, "qty", qty);
        form.attemptSave();
    }

    public void attemptSaveWithoutDeliveryDate(String customer, String itemCode, String qty) {
        openNewSalesOrderForm();
        form.selectLinkField("customer", customer);
        form.fillField("delivery_date", "");
        childTable.selectLinkInCell("items", 0, "item_code", itemCode);
        childTable.setCellValue("items", 0, "qty", qty);
        form.attemptSave();
    }

    public void attemptSubmitWithQty(String customer, String deliveryDate, String itemCode, String qty, String rate) {
        openNewSalesOrderForm();
        form.selectLinkField("customer", customer);
        form.setDate("delivery_date", deliveryDate);
        childTable.selectLinkInCell("items", 0, "item_code", itemCode);
        childTable.setCellValue("items", 0, "qty", qty);
        childTable.setCellValue("items", 0, "rate", rate);
        form.attemptSave();
        if (!form.isErrorDialogVisible() && form.isPrimaryActionText("Submit")) {
            form.attemptSubmit();
        }
    }

    public String getErrorDialogText() { return form.getErrorDialogText(); }
    public boolean isPrimaryActionText(String text) { return form.isPrimaryActionText(text); }
    public boolean isButtonVisible(String text) { return form.isButtonVisible(text); }
}
