package com.erpnext.pages.accounting;

import com.erpnext.components.AwesomebarComponent;
import com.erpnext.components.ChildTableComponent;
import com.erpnext.components.FrappeFormComponent;
import com.erpnext.utils.WaitUtils;
import com.microsoft.playwright.Page;

/** Page Object for the ERPNext Journal Entry doctype. */
public class JournalEntryPage {
    private final Page page;
    private final AwesomebarComponent awesomebar;
    private final FrappeFormComponent form;
    private final ChildTableComponent childTable;

    public JournalEntryPage(Page page) {
        this.page = page;
        this.awesomebar = new AwesomebarComponent(page);
        this.form = new FrappeFormComponent(page);
        this.childTable = new ChildTableComponent(page);
    }

    public void createBalancedEntry(String debitAccount, String creditAccount, String amount,
                                    String postingDate, String userRemark) {
        fillJournalEntry(debitAccount, amount, creditAccount, amount, postingDate, userRemark);
        form.clickSave();
    }

    public void createAndSubmitBalancedEntry(String debitAccount, String creditAccount, String amount,
                                             String postingDate, String userRemark) {
        createBalancedEntry(debitAccount, creditAccount, amount, postingDate, userRemark);
        submit();
    }

    public void attemptCreateUnbalancedEntry(String debitAccount, String debitAmount,
                                             String creditAccount, String creditAmount,
                                             String postingDate) {
        fillJournalEntry(debitAccount, debitAmount, creditAccount, creditAmount, postingDate,
                "Automated unbalanced Journal Entry validation test");
        form.attemptSave();
        form.waitForSaveOrErrorDialog();
        if (!form.isErrorDialogVisible() && form.isPrimaryActionText("Submit")) {
            form.attemptSubmit();
            form.waitForSaveOrErrorDialog();
        }
    }

    private void fillJournalEntry(String debitAccount, String debitAmount,
                                  String creditAccount, String creditAmount,
                                  String postingDate, String userRemark) {
        awesomebar.openNewDoc("Journal Entry");
        if (postingDate != null && !postingDate.isBlank()) {
            form.setDate("posting_date", postingDate);
        }
        ensureRowCount("accounts", 2);

        childTable.selectLinkInCell("accounts", 0, "account", debitAccount);
        childTable.setCellValue("accounts", 0, "debit_in_account_currency", debitAmount);

        childTable.selectLinkInCell("accounts", 1, "account", creditAccount);
        childTable.setCellValue("accounts", 1, "credit_in_account_currency", creditAmount);

        if (userRemark != null && !userRemark.isBlank()) {
            // In ERPNext v16, user_remark lives on the 'More Info' tab rather than 'Details'.
            com.microsoft.playwright.Locator remark = page.locator("[data-fieldname='user_remark'] textarea:visible").first();
            if (remark.count() > 0 && remark.isVisible()) {
                remark.fill(userRemark);
            }
        }
        WaitUtils.waitForAjax(page);
    }

    private void ensureRowCount(String tableFieldname, int requiredRows) {
        while (childTable.getRowCount(tableFieldname) < requiredRows) {
            childTable.addRow(tableFieldname);
        }
    }

    public void submit() {
        if (form.isPrimaryActionText("Save")) {
            form.clickSave();
        }
        form.clickSubmit();
    }

    public String getStatus() {
        return form.getStatusPill();
    }

    public int getDocStatus() {
        Object docStatus = page.evaluate(
                "() => window.cur_frm && window.cur_frm.doc && window.cur_frm.doc.docstatus != null ? Number(window.cur_frm.doc.docstatus) : -1");
        return docStatus instanceof Number ? ((Number) docStatus).intValue() : -1;
    }

    public boolean isSubmitted() {
        return getDocStatus() == 1;
    }

    public String getDocumentName() {
        Object name = page.evaluate("() => window.cur_frm && window.cur_frm.doc ? window.cur_frm.doc.name : ''");
        return name == null ? "" : name.toString().trim();
    }

    public double getTotalDebitValue() {
        return getDocDouble("total_debit");
    }

    public double getTotalCreditValue() {
        return getDocDouble("total_credit");
    }

    public double getDifferenceValue() {
        return getDocDouble("difference");
    }

    public String getErrorDialogText() {
        return form.getErrorDialogText();
    }

    public boolean isErrorDialogVisible() {
        return form.isErrorDialogVisible();
    }

    private double getDocDouble(String fieldname) {
        Object val = page.evaluate(
                "fn => window.cur_frm && window.cur_frm.doc && window.cur_frm.doc[fn] != null ? Number(window.cur_frm.doc[fn]) : 0",
                fieldname);
        return val instanceof Number ? ((Number) val).doubleValue() : 0.0;
    }
}
