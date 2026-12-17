package com.erpnext.pages.accounting;

import com.erpnext.components.FrappeFormComponent;
import com.microsoft.playwright.Page;

/** Page Object for Payment Entry. */
public class PaymentEntryPage {
    private final FrappeFormComponent form;
    public PaymentEntryPage(Page page) { form = new FrappeFormComponent(page); }
    public void saveAndSubmitPayment(String modeOfPayment, String referenceNo, String referenceDate) {
        if (modeOfPayment != null && !modeOfPayment.isBlank()) form.selectLinkField("mode_of_payment", modeOfPayment);
        if (referenceNo != null && !referenceNo.isBlank()) form.fillField("reference_no", referenceNo);
        if (referenceDate != null && !referenceDate.isBlank()) form.setDate("reference_date", referenceDate);
        form.clickSave();
        form.clickSubmit();
    }
    public String getStatus() { return form.getStatusPill(); }
}
