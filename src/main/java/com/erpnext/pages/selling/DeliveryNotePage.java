package com.erpnext.pages.selling;

import com.erpnext.components.AwesomebarComponent;
import com.erpnext.components.ChildTableComponent;
import com.erpnext.components.FrappeFormComponent;
import com.microsoft.playwright.Page;

/** Page Object for Delivery Note. */
public class DeliveryNotePage {
    private final AwesomebarComponent awesomebar;
    private final FrappeFormComponent form;
    private final ChildTableComponent childTable;

    public DeliveryNotePage(Page page) {
        awesomebar = new AwesomebarComponent(page);
        form = new FrappeFormComponent(page);
        childTable = new ChildTableComponent(page);
    }

    public void createDeliveryNote(String customer, String itemCode, String qty, String rate, String sourceWarehouse) {
        awesomebar.openNewDoc("Delivery Note");
        form.selectLinkField("customer", customer);
        form.selectLinkField("set_warehouse", sourceWarehouse);
        childTable.selectLinkInCell("items", 0, "item_code", itemCode);
        childTable.setCellValue("items", 0, "qty", qty);
        if (rate != null && !rate.isBlank()) {
            childTable.setCellValue("items", 0, "rate", rate);
        }
        form.clickSave();
        form.clickSubmit();
    }

    public void saveAndSubmit() { form.clickSave(); form.clickSubmit(); }
    public void makeSalesInvoice() { form.clickCreateOption("Sales Invoice"); }
    public String getStatus() { return form.getStatusPill(); }
}
