package com.erpnext.pages.selling;

import com.erpnext.components.AwesomebarComponent;
import com.erpnext.components.FrappeFormComponent;
import com.microsoft.playwright.Page;

/** Page Object for the ERPNext Customer doctype. */
public class CustomerPage {
    private final AwesomebarComponent awesomebar;
    private final FrappeFormComponent form;

    public CustomerPage(Page page) {
        awesomebar = new AwesomebarComponent(page);
        form = new FrappeFormComponent(page);
    }

    public void createCustomer(String customerName) {
        awesomebar.openNewDoc("Customer");
        form.fillField("customer_name", customerName);
        form.clickSave();
    }

    public void attemptCreateCustomer(String customerName) {
        awesomebar.openNewDoc("Customer");
        form.fillField("customer_name", customerName);
        form.attemptSave();
    }

    public void waitForSaveOrErrorDialog() {
        form.waitForSaveOrErrorDialog();
    }

    public boolean isErrorDialogVisible() {
        return form.isErrorDialogVisible();
    }

    public String getErrorDialogText() {
        return form.getErrorDialogText();
    }

    public String getCustomerTitle() {
        return form.getFormTitle();
    }

    public String getCustomerNameValue() {
        return form.getFieldValue("customer_name");
    }
}
