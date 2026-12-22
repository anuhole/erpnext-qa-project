package com.erpnext.pages.accounting;

import com.erpnext.components.AwesomebarComponent;
import com.erpnext.components.ChildTableComponent;
import com.erpnext.components.FrappeFormComponent;
import com.erpnext.utils.WaitUtils;
import com.microsoft.playwright.Locator;
import com.microsoft.playwright.Page;

/** Page Object for Payment Entry. */
public class PaymentEntryPage {
    private final Page page;
    private final AwesomebarComponent awesomebar;
    private final FrappeFormComponent form;
    private final ChildTableComponent childTable;

    public PaymentEntryPage(Page page) {
        this.page = page;
        awesomebar = new AwesomebarComponent(page);
        form = new FrappeFormComponent(page);
        childTable = new ChildTableComponent(page);
    }

    public void saveAndSubmitPayment(String modeOfPayment, String referenceNo, String referenceDate) {
        if (modeOfPayment != null && !modeOfPayment.isBlank()) {
            form.selectLinkField("mode_of_payment", modeOfPayment);
        }
        if (referenceNo != null && !referenceNo.isBlank()) {
            fillIfVisible("reference_no", referenceNo);
        }
        if (referenceDate != null && !referenceDate.isBlank()) {
            setDateIfVisible("reference_date", referenceDate);
        }
        form.clickSave();
        form.clickSubmit();
    }

    public void saveAndSubmitPartialPayment(String paidAmount, String modeOfPayment,
                                            String referenceNo, String referenceDate) {
        if (modeOfPayment != null && !modeOfPayment.isBlank()) {
            form.selectLinkField("mode_of_payment", modeOfPayment);
        }
        form.fillField("paid_amount", paidAmount);
        fillIfVisible("received_amount", paidAmount);
        WaitUtils.waitForAjax(page);

        if (childTable.getRowCount("references") > 0) {
            childTable.setCellValue("references", 0, "allocated_amount", paidAmount);
        }
        if (referenceNo != null && !referenceNo.isBlank()) {
            fillIfVisible("reference_no", referenceNo);
        }
        if (referenceDate != null && !referenceDate.isBlank()) {
            setDateIfVisible("reference_date", referenceDate);
        }
        form.clickSave();
        form.clickSubmit();
    }

    public void attemptOverpaymentReceive(String customer, String salesInvoiceName,
                                          String paidAmount, String allocatedAmount,
                                          String modeOfPayment, String referenceNo, String referenceDate) {
        awesomebar.openNewDoc("Payment Entry");
        form.selectDropdown("payment_type", "Receive");
        form.selectLinkField("party_type", "Customer");
        form.selectLinkField("party", customer);
        if (modeOfPayment != null && !modeOfPayment.isBlank()) {
            form.selectLinkField("mode_of_payment", modeOfPayment);
        }
        form.fillField("paid_amount", paidAmount);
        fillIfVisible("received_amount", paidAmount);
        WaitUtils.waitForAjax(page);

        if (childTable.getRowCount("references") == 0) {
            childTable.addRow("references");
        }
        childTable.selectLinkInCell("references", 0, "reference_doctype", "Sales Invoice");
        childTable.selectLinkInCell("references", 0, "reference_name", salesInvoiceName);
        WaitUtils.waitForAjax(page);
        childTable.setCellValue("references", 0, "allocated_amount", allocatedAmount);

        if (referenceNo != null && !referenceNo.isBlank()) {
            fillIfVisible("reference_no", referenceNo);
        }
        if (referenceDate != null && !referenceDate.isBlank()) {
            setDateIfVisible("reference_date", referenceDate);
        }
        form.attemptSave();
        form.waitForSaveOrErrorDialog();
        if (!form.isErrorDialogVisible() && form.isPrimaryActionText("Submit")) {
            form.attemptSubmit();
            form.waitForSaveOrErrorDialog();
        }
    }

    public String getStatus() { return form.getStatusPill(); }
    public String getErrorDialogText() { return form.getErrorDialogText(); }
    public boolean isErrorDialogVisible() { return form.isErrorDialogVisible(); }

    public String getDocumentName() {
        Object name = page.evaluate("() => window.cur_frm && window.cur_frm.doc ? window.cur_frm.doc.name : ''");
        return name == null ? "" : name.toString().trim();
    }

    private void fillIfVisible(String fieldname, String value) {
        Locator input = page.locator("[data-fieldname='" + fieldname + "'] input:visible").first();
        if (input.count() > 0 && input.isVisible() && input.isEnabled()) {
            form.fillField(fieldname, value);
        }
    }

    private void setDateIfVisible(String fieldname, String value) {
        Locator input = page.locator("[data-fieldname='" + fieldname + "'] input:visible").first();
        if (input.count() > 0 && input.isVisible() && input.isEnabled()) {
            form.setDate(fieldname, value);
        }
    }
}
