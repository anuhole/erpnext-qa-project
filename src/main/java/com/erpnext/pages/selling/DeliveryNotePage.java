package com.erpnext.pages.selling;

import com.erpnext.components.FrappeFormComponent;
import com.microsoft.playwright.Page;

/** Page Object for Delivery Note. */
public class DeliveryNotePage {
    private final FrappeFormComponent form;
    public DeliveryNotePage(Page page) { form = new FrappeFormComponent(page); }
    public void saveAndSubmit() { form.clickSave(); form.clickSubmit(); }
    public void makeSalesInvoice() { form.clickCreateOption("Sales Invoice"); }
    public String getStatus() { return form.getStatusPill(); }
}
