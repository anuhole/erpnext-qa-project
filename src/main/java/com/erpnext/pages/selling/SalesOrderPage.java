package com.erpnext.pages.selling;

import com.erpnext.components.*;
import com.microsoft.playwright.Page;

/** Page Object for Sales Order. */
public class SalesOrderPage {
    private final AwesomebarComponent awesomebar;
    private final FrappeFormComponent form;
    private final ChildTableComponent childTable;
    public SalesOrderPage(Page page) {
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
}
