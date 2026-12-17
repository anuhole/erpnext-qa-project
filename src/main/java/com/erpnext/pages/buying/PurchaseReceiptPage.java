package com.erpnext.pages.buying;

import com.erpnext.components.FrappeFormComponent;
import com.microsoft.playwright.Page;

/** Page Object for Purchase Receipt. */
public class PurchaseReceiptPage {
    private final FrappeFormComponent form;
    public PurchaseReceiptPage(Page page) { form = new FrappeFormComponent(page); }
    public void saveAndSubmit() { form.clickSave(); form.clickSubmit(); }
    public void makePurchaseInvoice() { form.clickCreateOption("Purchase Invoice"); }
    public String getStatus() { return form.getStatusPill(); }
}
