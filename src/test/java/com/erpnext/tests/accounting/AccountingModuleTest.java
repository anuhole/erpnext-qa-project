package com.erpnext.tests.accounting;

import com.erpnext.base.BaseTest;
import com.erpnext.config.ConfigReader;
import com.erpnext.utils.JsonDataReader;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.microsoft.playwright.APIResponse;
import com.microsoft.playwright.options.RequestOptions;
import io.qameta.allure.Epic;
import io.qameta.allure.Feature;
import io.qameta.allure.Severity;
import io.qameta.allure.SeverityLevel;
import io.qameta.allure.Story;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.testng.Assert;
import org.testng.annotations.Test;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Automated coverage for ERPNext Accounting module (TC_ACC_001 through TC_ACC_020). */
@Epic("ERPNext")
@Feature("Accounting Module")
public class AccountingModuleTest extends BaseTest {
    private static final Logger LOG = LoggerFactory.getLogger(AccountingModuleTest.class);
    private static final ObjectMapper MAPPER = new ObjectMapper();
    private static final String DATA_FILE = "accounting_data.json";
    private static final double AMOUNT_DELTA = 0.05;

    private static final Object CUSTOMER_LOCK = new Object();
    private static final Object SUPPLIER_LOCK = new Object();
    private static final Object ITEM_LOCK = new Object();
    private static final Object ACCOUNT_LOCK = new Object();
    private static final Object TAX_TEMPLATE_LOCK = new Object();
    private static final Object ACCOUNTING_PERIOD_LOCK = new Object();

    // =========================================================================
    // Test Cases: Chart of Accounts (TC_ACC_001 - TC_ACC_002)
    // =========================================================================

    @Test(groups = {"accounting", "smoke", "regression"},
            description = "TC_ACC_001 [CRITICAL / P1 - High]: Create a new ledger account under Indirect Expenses")
    @Story("TC_ACC_001 - Create valid ledger account")
    @Severity(SeverityLevel.CRITICAL)
    public void testTC_ACC_001_CreateValidAccount() {
        Map<String, String> coa = JsonDataReader.getTestData(DATA_FILE, "chartOfAccounts");
        String company = getDefaultCompany();
        String parentAccount = findAccountName(company, coa.get("parentAccount"), true);
        Assert.assertNotNull(parentAccount,
                "TC_ACC_001: Parent group '" + coa.get("parentAccount") + "' not found for company " + company);

        String accountName = coa.get("newAccountPrefix") + " " + System.currentTimeMillis();
        boolean isGroup = "1".equals(coa.get("isGroup"));
        LOG.info("Running TC_ACC_001: company='{}', parent='{}', account='{}'", company, parentAccount, accountName);

        chartOfAccountsPage().createChildAccount(company, parentAccount, accountName, isGroup, coa.get("accountType"));

        // Verify persistence via Chart of Accounts reload and API check.
        Assert.assertTrue(chartOfAccountsPage().isAccountVisibleUnderParent(company, parentAccount, accountName),
                "TC_ACC_001: Expected newly created account '" + accountName
                        + "' under '" + parentAccount + "' after reload.");
        JsonNode created = findAccountDoc(company, accountName, isGroup);
        Assert.assertNotNull(created, "TC_ACC_001: Created account not found in ERPNext: " + accountName);
        Assert.assertEquals(created.path("parent_account").asText(), parentAccount,
                "TC_ACC_001: Unexpected parent_account on created account.");
        Assert.assertEquals(created.path("account_type").asText(), coa.get("accountType"),
                "TC_ACC_001: Unexpected account_type on created account.");
    }

    @Test(groups = {"accounting", "regression"},
            description = "TC_ACC_002 [NORMAL / P2 - Medium]: Verify validation when creating an Account without Account Name")
    @Story("TC_ACC_002 - Account missing mandatory name")
    @Severity(SeverityLevel.NORMAL)
    public void testTC_ACC_002_CreateAccountMissingName() {
        Map<String, String> coa = JsonDataReader.getTestData(DATA_FILE, "chartOfAccounts");
        String company = getDefaultCompany();
        String parentAccount = findAccountName(company, coa.get("negativeParentAccount"), true);
        Assert.assertNotNull(parentAccount,
                "TC_ACC_002: Parent group '" + coa.get("negativeParentAccount") + "' not found for company " + company);

        chartOfAccountsPage().attemptCreateChildAccountWithoutName(company, parentAccount);
        String errorText = chartOfAccountsPage().getValidationErrorText().toLowerCase();
        LOG.info("TC_ACC_002 validation message: {}", errorText);
        Assert.assertTrue(errorText.contains("account name")
                        || errorText.contains("missing")
                        || errorText.contains("required")
                        || errorText.contains("mandatory"),
                "TC_ACC_002: Expected mandatory field validation error for Account Name, got: " + errorText);
    }

    // =========================================================================
    // Test Cases: Sales Invoice (TC_ACC_003 - TC_ACC_006)
    // =========================================================================

    @Test(groups = {"accounting", "smoke", "regression"},
            description = "TC_ACC_003 [CRITICAL / P1 - High]: Create and submit a valid Sales Invoice")
    @Story("TC_ACC_003 - Create and submit Sales Invoice")
    @Severity(SeverityLevel.CRITICAL)
    public void testTC_ACC_003_CreateAndSubmitSalesInvoice() {
        Map<String, String> defaults = JsonDataReader.getTestData(DATA_FILE, "defaults");
        Map<String, String> data = JsonDataReader.getTestData(DATA_FILE, "salesInvoice");
        String company = getDefaultCompany();
        String today = LocalDate.now().toString();
        String customer = ensureCustomerExists(defaults.get("customer"));
        String itemCode = ensureAccountingItemExists(defaults);
        double expectedTotal = Double.parseDouble(data.get("expectedTotal"));

        salesInvoicePage().createInvoice(customer, today, today, itemCode, data.get("qty"), data.get("rate"));
        salesInvoicePage().submitInvoice();
        String invoiceName = salesInvoicePage().getDocumentName();
        LOG.info("TC_ACC_003 submitted Sales Invoice: {}", invoiceName);

        Assert.assertEquals(salesInvoicePage().getStatus(), data.get("expectedStatus"),
                "TC_ACC_003: Expected submitted Sales Invoice status to be Unpaid.");
        Assert.assertEquals(salesInvoicePage().getGrandTotalValue(), expectedTotal, AMOUNT_DELTA,
                "TC_ACC_003: Unexpected Sales Invoice Grand Total.");

        accountingReportPage().openGeneralLedger(company, today, today, invoiceName, false);
        List<Map<String, Object>> glRows = accountingReportPage().getVoucherRows();
        Assert.assertFalse(glRows.isEmpty(),
                "TC_ACC_003: Expected General Ledger entries for Sales Invoice " + invoiceName);

        double totalDebit = glRows.stream().mapToDouble(r -> accountingReportPage().asDouble(r.get("debit"))).sum();
        double totalCredit = glRows.stream().mapToDouble(r -> accountingReportPage().asDouble(r.get("credit"))).sum();
        Assert.assertEquals(totalDebit, expectedTotal, AMOUNT_DELTA,
                "TC_ACC_003: Expected GL total Debit to equal " + expectedTotal);
        Assert.assertEquals(totalCredit, expectedTotal, AMOUNT_DELTA,
                "TC_ACC_003: Expected GL total Credit to equal " + expectedTotal);

        boolean hasReceivableDebit = glRows.stream().anyMatch(r -> {
            String acct = String.valueOf(r.get("account")).toLowerCase();
            String party = String.valueOf(r.get("party"));
            double debit = accountingReportPage().asDouble(r.get("debit"));
            return debit > 0 && (acct.contains("debtor") || acct.contains("receivable") || customer.equals(party));
        });
        boolean hasSalesCredit = glRows.stream().anyMatch(r -> {
            String acct = String.valueOf(r.get("account")).toLowerCase();
            double credit = accountingReportPage().asDouble(r.get("credit"));
            return credit > 0 && (acct.contains("sales") || acct.contains("income") || acct.contains("revenue"));
        });
        Assert.assertTrue(hasReceivableDebit,
                "TC_ACC_003: Expected Debit GL entry to Debtors/Receivable account for " + invoiceName + ". Rows: " + glRows);
        Assert.assertTrue(hasSalesCredit,
                "TC_ACC_003: Expected Credit GL entry to Sales/Income account for " + invoiceName + ". Rows: " + glRows);
    }

    @Test(groups = {"accounting", "regression"},
            description = "TC_ACC_004 [NORMAL / P2 - Medium]: Verify validation when creating Sales Invoice without Customer")
    @Story("TC_ACC_004 - Sales Invoice missing Customer")
    @Severity(SeverityLevel.NORMAL)
    public void testTC_ACC_004_SalesInvoiceMissingCustomer() {
        Map<String, String> defaults = JsonDataReader.getTestData(DATA_FILE, "defaults");
        Map<String, String> data = JsonDataReader.getTestData(DATA_FILE, "salesInvoice");
        String itemCode = ensureAccountingItemExists(defaults);

        salesInvoicePage().attemptCreateWithoutCustomer(
                itemCode, data.get("missingCustomerQty"), data.get("missingCustomerRate"));
        String errorText = salesInvoicePage().getErrorDialogText().toLowerCase();
        Assert.assertTrue(errorText.contains("customer") || errorText.contains("missing"),
                "TC_ACC_004: Expected mandatory field error for Customer, got: " + errorText);
    }

    @Test(groups = {"accounting", "regression"},
            description = "TC_ACC_005 [MAJOR / P1 - High]: Create and submit Sales Invoice with 18% Sales Tax")
    @Story("TC_ACC_005 - Sales Invoice with tax")
    @Severity(SeverityLevel.CRITICAL)
    public void testTC_ACC_005_SalesInvoiceWithTax() {
        Map<String, String> defaults = JsonDataReader.getTestData(DATA_FILE, "defaults");
        Map<String, String> data = JsonDataReader.getTestData(DATA_FILE, "salesInvoiceTax");
        String company = getDefaultCompany();
        String today = LocalDate.now().toString();
        String customer = ensureCustomerExists(defaults.get("customer"));
        String itemCode = ensureAccountingItemExists(defaults);
        TaxTemplateInfo taxInfo = ensureSalesTaxTemplate(
                company,
                data.get("taxTemplatePrefix"),
                data.get("taxAccountName"),
                Double.parseDouble(data.get("taxRate")));

        double expectedTax = Double.parseDouble(data.get("expectedTaxAmount"));
        double expectedGrandTotal = Double.parseDouble(data.get("expectedGrandTotal"));
        LOG.info("TC_ACC_005 using tax template '{}' (tax account '{}')", taxInfo.templateName, taxInfo.taxAccount);

        salesInvoicePage().createInvoiceWithTaxTemplate(
                customer, today, today, itemCode, data.get("qty"), data.get("rate"), taxInfo.templateName);
        Assert.assertEquals(salesInvoicePage().getTotalTaxesAndChargesValue(), expectedTax, AMOUNT_DELTA,
                "TC_ACC_005: Expected calculated tax amount to be " + expectedTax);
        Assert.assertEquals(salesInvoicePage().getGrandTotalValue(), expectedGrandTotal, AMOUNT_DELTA,
                "TC_ACC_005: Expected calculated Grand Total to be " + expectedGrandTotal);

        salesInvoicePage().submitInvoice();
        String invoiceName = salesInvoicePage().getDocumentName();
        Assert.assertEquals(salesInvoicePage().getStatus(), "Unpaid",
                "TC_ACC_005: Expected submitted taxed Sales Invoice status to be Unpaid.");

        accountingReportPage().openGeneralLedger(company, today, today, invoiceName, false);
        List<Map<String, Object>> glRows = accountingReportPage().getVoucherRows();
        Assert.assertFalse(glRows.isEmpty(),
                "TC_ACC_005: Expected GL entries for taxed Sales Invoice " + invoiceName);

        boolean taxPosted = glRows.stream().anyMatch(r -> {
            String acct = String.valueOf(r.get("account"));
            double credit = accountingReportPage().asDouble(r.get("credit"));
            return Math.abs(credit - expectedTax) <= AMOUNT_DELTA
                    && (acct.equalsIgnoreCase(taxInfo.taxAccount)
                    || acct.toLowerCase().contains("tax")
                    || acct.toLowerCase().contains("gst"));
        });
        Assert.assertTrue(taxPosted,
                "TC_ACC_005: Expected tax liability credit of " + expectedTax
                        + " posted to '" + taxInfo.taxAccount + "'. GL rows: " + glRows);
    }

    @Test(groups = {"accounting", "regression"},
            description = "TC_ACC_006 [MAJOR / P1 - High]: Cancel a submitted Sales Invoice and verify GL reversal")
    @Story("TC_ACC_006 - Cancel Sales Invoice GL reversal")
    @Severity(SeverityLevel.CRITICAL)
    public void testTC_ACC_006_CancelSubmittedSalesInvoice() {
        Map<String, String> defaults = JsonDataReader.getTestData(DATA_FILE, "defaults");
        Map<String, String> data = JsonDataReader.getTestData(DATA_FILE, "cancelSalesInvoice");
        String company = getDefaultCompany();
        String today = LocalDate.now().toString();
        String customer = ensureCustomerExists(defaults.get("customer"));
        String itemCode = ensureAccountingItemExists(defaults);

        salesInvoicePage().createInvoice(customer, today, today, itemCode, data.get("qty"), data.get("rate"));
        salesInvoicePage().submitInvoice();
        String invoiceName = salesInvoicePage().getDocumentName();
        Assert.assertEquals(salesInvoicePage().getStatus(), "Unpaid",
                "TC_ACC_006: Expected freshly submitted Sales Invoice to be Unpaid before cancellation.");

        salesInvoicePage().cancelInvoice();
        Assert.assertEquals(salesInvoicePage().getStatus(), data.get("expectedStatus"),
                "TC_ACC_006: Expected cancelled Sales Invoice status to be Cancelled.");

        accountingReportPage().openGeneralLedger(company, today, today, invoiceName, true);
        List<Map<String, Object>> glRows = accountingReportPage().getVoucherRows();
        Assert.assertFalse(glRows.isEmpty(),
                "TC_ACC_006: Expected cancelled and reversing GL rows when show_cancelled_entries=1 for " + invoiceName);

        Map<String, Double> netByAccount = new LinkedHashMap<>();
        double totalDebit = 0.0;
        double totalCredit = 0.0;
        for (Map<String, Object> row : glRows) {
            String account = String.valueOf(row.get("account"));
            double debit = accountingReportPage().asDouble(row.get("debit"));
            double credit = accountingReportPage().asDouble(row.get("credit"));
            totalDebit += debit;
            totalCredit += credit;
            netByAccount.merge(account, debit - credit, Double::sum);
        }
        Assert.assertEquals(totalDebit, totalCredit, AMOUNT_DELTA,
                "TC_ACC_006: Expected total Debit to equal total Credit for cancelled invoice GL rows.");
        for (Map.Entry<String, Double> entry : netByAccount.entrySet()) {
            Assert.assertEquals(entry.getValue(), 0.0, AMOUNT_DELTA,
                    "TC_ACC_006: Expected reversing GL entries to net to 0 for account '" + entry.getKey() + "'.");
        }
    }

    // =========================================================================
    // Test Cases: Purchase Invoice (TC_ACC_007 - TC_ACC_008)
    // =========================================================================

    @Test(groups = {"accounting", "smoke", "regression"},
            description = "TC_ACC_007 [CRITICAL / P1 - High]: Create and submit a valid Purchase Invoice")
    @Story("TC_ACC_007 - Create and submit Purchase Invoice")
    @Severity(SeverityLevel.CRITICAL)
    public void testTC_ACC_007_CreateAndSubmitPurchaseInvoice() {
        Map<String, String> defaults = JsonDataReader.getTestData(DATA_FILE, "defaults");
        Map<String, String> data = JsonDataReader.getTestData(DATA_FILE, "purchaseInvoice");
        String company = getDefaultCompany();
        String today = LocalDate.now().toString();
        String supplier = ensureSupplierExists(defaults.get("supplier"));
        String itemCode = ensureAccountingItemExists(defaults);
        double expectedTotal = Double.parseDouble(data.get("expectedTotal"));

        purchaseInvoicePage().createInvoice(supplier, today, today, itemCode, data.get("qty"), data.get("rate"));
        purchaseInvoicePage().submitInvoice();
        String invoiceName = purchaseInvoicePage().getDocumentName();
        LOG.info("TC_ACC_007 submitted Purchase Invoice: {}", invoiceName);

        Assert.assertEquals(purchaseInvoicePage().getStatus(), data.get("expectedStatus"),
                "TC_ACC_007: Expected submitted Purchase Invoice status to be Unpaid.");
        Assert.assertEquals(purchaseInvoicePage().getGrandTotalValue(), expectedTotal, AMOUNT_DELTA,
                "TC_ACC_007: Unexpected Purchase Invoice Grand Total.");

        accountingReportPage().openGeneralLedger(company, today, today, invoiceName, false);
        List<Map<String, Object>> glRows = accountingReportPage().getVoucherRows();
        Assert.assertFalse(glRows.isEmpty(),
                "TC_ACC_007: Expected General Ledger entries for Purchase Invoice " + invoiceName);

        boolean hasPayableCredit = glRows.stream().anyMatch(r -> {
            String acct = String.valueOf(r.get("account")).toLowerCase();
            String party = String.valueOf(r.get("party"));
            double credit = accountingReportPage().asDouble(r.get("credit"));
            return Math.abs(credit - expectedTotal) <= AMOUNT_DELTA
                    && (acct.contains("creditor") || acct.contains("payable") || supplier.equals(party));
        });
        Assert.assertTrue(hasPayableCredit,
                "TC_ACC_007: Expected Creditors/Payable account to be credited by " + expectedTotal
                        + ". GL rows: " + glRows);
    }

    @Test(groups = {"accounting", "regression"},
            description = "TC_ACC_008 [NORMAL / P2 - Medium]: Verify validation when creating Purchase Invoice without Supplier")
    @Story("TC_ACC_008 - Purchase Invoice missing Supplier")
    @Severity(SeverityLevel.NORMAL)
    public void testTC_ACC_008_PurchaseInvoiceMissingSupplier() {
        Map<String, String> defaults = JsonDataReader.getTestData(DATA_FILE, "defaults");
        Map<String, String> data = JsonDataReader.getTestData(DATA_FILE, "purchaseInvoice");
        String itemCode = ensureAccountingItemExists(defaults);

        purchaseInvoicePage().attemptCreateWithoutSupplier(
                itemCode, data.get("missingSupplierQty"), data.get("missingSupplierRate"));
        String errorText = purchaseInvoicePage().getErrorDialogText().toLowerCase();
        Assert.assertTrue(errorText.contains("supplier") || errorText.contains("missing"),
                "TC_ACC_008: Expected mandatory field error for Supplier, got: " + errorText);
    }

    // =========================================================================
    // Test Cases: Payment Entry (TC_ACC_009 - TC_ACC_011)
    // =========================================================================

    @Test(groups = {"accounting", "smoke", "regression"},
            description = "TC_ACC_009 [CRITICAL / P1 - High]: Record full incoming Payment Entry against a Sales Invoice")
    @Story("TC_ACC_009 - Full incoming Payment Entry")
    @Severity(SeverityLevel.CRITICAL)
    public void testTC_ACC_009_PaymentEntryReceiveFull() {
        Map<String, String> defaults = JsonDataReader.getTestData(DATA_FILE, "defaults");
        Map<String, String> data = JsonDataReader.getTestData(DATA_FILE, "paymentReceiveFull");
        String company = getDefaultCompany();
        String today = LocalDate.now().toString();
        String customer = ensureCustomerExists(defaults.get("customer"));
        String itemCode = ensureAccountingItemExists(defaults);
        String mode = resolveModeOfPayment(company,
                defaults.get("preferredModeOfPayment"), defaults.get("fallbackModeOfPayment"));
        String referenceNo = "REF-" + System.currentTimeMillis();

        salesInvoicePage().createInvoice(customer, today, today, itemCode,
                data.get("invoiceQty"), data.get("invoiceRate"));
        salesInvoicePage().submitInvoice();
        String invoiceName = salesInvoicePage().getDocumentName();

        salesInvoicePage().createPaymentFromInvoice();
        paymentEntryPage().saveAndSubmitPayment(mode, referenceNo, today);
        Assert.assertEquals(paymentEntryPage().getStatus(), data.get("expectedPaymentStatus"),
                "TC_ACC_009: Expected Payment Entry status to be Submitted.");

        salesInvoicePage().openInvoice(invoiceName);
        Assert.assertEquals(salesInvoicePage().getStatus(), data.get("expectedInvoiceStatus"),
                "TC_ACC_009: Expected linked Sales Invoice status to update to Paid.");
        Assert.assertEquals(salesInvoicePage().getOutstandingAmountValue(), 0.0, AMOUNT_DELTA,
                "TC_ACC_009: Expected Sales Invoice outstanding amount to be 0 after full payment.");
    }

    @Test(groups = {"accounting", "regression"},
            description = "TC_ACC_010 [MAJOR / P1 - High]: Record partial outgoing Payment Entry against a Purchase Invoice")
    @Story("TC_ACC_010 - Partial outgoing Payment Entry")
    @Severity(SeverityLevel.CRITICAL)
    public void testTC_ACC_010_PaymentEntryPayPartial() {
        Map<String, String> defaults = JsonDataReader.getTestData(DATA_FILE, "defaults");
        Map<String, String> data = JsonDataReader.getTestData(DATA_FILE, "paymentPayPartial");
        String company = getDefaultCompany();
        String today = LocalDate.now().toString();
        String supplier = ensureSupplierExists(defaults.get("supplier"));
        String itemCode = ensureAccountingItemExists(defaults);
        String mode = resolveModeOfPayment(company,
                defaults.get("preferredModeOfPayment"), defaults.get("fallbackModeOfPayment"));
        String referenceNo = "PAY-" + System.currentTimeMillis();
        double expectedOutstanding = Double.parseDouble(data.get("expectedOutstanding"));

        purchaseInvoicePage().createInvoice(supplier, today, today, itemCode,
                data.get("invoiceQty"), data.get("invoiceRate"));
        purchaseInvoicePage().submitInvoice();
        String invoiceName = purchaseInvoicePage().getDocumentName();

        purchaseInvoicePage().createPaymentFromInvoice();
        paymentEntryPage().saveAndSubmitPartialPayment(data.get("paidAmount"), mode, referenceNo, today);
        Assert.assertEquals(paymentEntryPage().getStatus(), "Submitted",
                "TC_ACC_010: Expected partial Payment Entry status to be Submitted.");

        purchaseInvoicePage().openInvoice(invoiceName);
        Assert.assertEquals(purchaseInvoicePage().getStatus(), data.get("expectedInvoiceStatus"),
                "TC_ACC_010: Expected Purchase Invoice status to update to Partly Paid.");
        Assert.assertEquals(purchaseInvoicePage().getOutstandingAmountValue(), expectedOutstanding, AMOUNT_DELTA,
                "TC_ACC_010: Expected Purchase Invoice outstanding amount to equal " + expectedOutstanding);
    }

    @Test(groups = {"accounting", "regression"},
            description = "TC_ACC_011 [NORMAL / P2 - Medium]: Verify overpayment allocation exceeding outstanding amount is blocked")
    @Story("TC_ACC_011 - Block overpayment allocation")
    @Severity(SeverityLevel.NORMAL)
    public void testTC_ACC_011_PaymentEntryOverpaymentBlocked() {
        Map<String, String> defaults = JsonDataReader.getTestData(DATA_FILE, "defaults");
        Map<String, String> data = JsonDataReader.getTestData(DATA_FILE, "paymentOverpayment");
        String company = getDefaultCompany();
        String today = LocalDate.now().toString();
        String customer = ensureCustomerExists(defaults.get("customer"));
        String itemCode = ensureAccountingItemExists(defaults);
        String mode = resolveModeOfPayment(company,
                defaults.get("preferredModeOfPayment"), defaults.get("fallbackModeOfPayment"));
        String referenceNo = "OVR-" + System.currentTimeMillis();

        salesInvoicePage().createInvoice(customer, today, today, itemCode,
                data.get("invoiceQty"), data.get("invoiceRate"));
        salesInvoicePage().submitInvoice();
        String invoiceName = salesInvoicePage().getDocumentName();

        paymentEntryPage().attemptOverpaymentReceive(
                customer,
                invoiceName,
                data.get("paidAmount"),
                data.get("allocatedAmount"),
                mode,
                referenceNo,
                today);

        String errorText = paymentEntryPage().getErrorDialogText().toLowerCase();
        LOG.info("TC_ACC_011 validation message: {}", errorText);
        Assert.assertTrue(errorText.contains("allocated")
                        || errorText.contains("outstanding")
                        || errorText.contains("cannot be greater")
                        || errorText.contains("exceed"),
                "TC_ACC_011: Expected error blocking allocated amount exceeding outstanding amount, got: " + errorText);
    }

    // =========================================================================
    // Test Cases: Journal Entry (TC_ACC_012 - TC_ACC_013)
    // =========================================================================

    @Test(groups = {"accounting", "smoke", "regression"},
            description = "TC_ACC_012 [CRITICAL / P1 - High]: Create and submit a balanced Journal Entry")
    @Story("TC_ACC_012 - Balanced Journal Entry")
    @Severity(SeverityLevel.CRITICAL)
    public void testTC_ACC_012_JournalEntryBalanced() {
        Map<String, String> data = JsonDataReader.getTestData(DATA_FILE, "journalEntry");
        String company = getDefaultCompany();
        String today = LocalDate.now().toString();
        String expenseAccount = ensureExpenseLeafAccount(company, data.get("expenseAccountBaseName"));
        String cashAccount = findCashOrBankLeafAccount(company, data.get("cashAccountBaseName"));
        double expectedAmount = Double.parseDouble(data.get("balancedAmount"));

        journalEntryPage().createAndSubmitBalancedEntry(
                expenseAccount, cashAccount, data.get("balancedAmount"), today,
                "TC_ACC_012 balanced journal entry");
        String voucherNo = journalEntryPage().getDocumentName();
        LOG.info("TC_ACC_012 submitted Journal Entry: {}", voucherNo);

        // In ERPNext v16, the submitted Journal Entry pill shows the Entry Type (e.g., "Journal Entry"), so assert docstatus == 1.
        Assert.assertTrue(journalEntryPage().isSubmitted(),
                "TC_ACC_012: Expected Journal Entry docstatus to be 1 (Submitted), got: "
                        + journalEntryPage().getDocStatus() + " (pill='" + journalEntryPage().getStatus() + "')");
        Assert.assertEquals(journalEntryPage().getTotalDebitValue(), expectedAmount, AMOUNT_DELTA,
                "TC_ACC_012: Expected Total Debit to equal " + expectedAmount);
        Assert.assertEquals(journalEntryPage().getTotalCreditValue(), expectedAmount, AMOUNT_DELTA,
                "TC_ACC_012: Expected Total Credit to equal " + expectedAmount);

        accountingReportPage().openGeneralLedger(company, today, today, voucherNo, false);
        List<Map<String, Object>> glRows = accountingReportPage().getVoucherRows();
        Assert.assertFalse(glRows.isEmpty(),
                "TC_ACC_012: Expected General Ledger entries for Journal Entry " + voucherNo);
        double glDebit = glRows.stream().mapToDouble(r -> accountingReportPage().asDouble(r.get("debit"))).sum();
        double glCredit = glRows.stream().mapToDouble(r -> accountingReportPage().asDouble(r.get("credit"))).sum();
        Assert.assertEquals(glDebit, expectedAmount, AMOUNT_DELTA, "TC_ACC_012: Unexpected GL Debit total.");
        Assert.assertEquals(glCredit, expectedAmount, AMOUNT_DELTA, "TC_ACC_012: Unexpected GL Credit total.");
    }

    @Test(groups = {"accounting", "regression"},
            description = "TC_ACC_013 [CRITICAL / P1 - High]: Verify system blocks submission of an unbalanced Journal Entry")
    @Story("TC_ACC_013 - Unbalanced Journal Entry blocked")
    @Severity(SeverityLevel.CRITICAL)
    public void testTC_ACC_013_JournalEntryUnbalanced() {
        Map<String, String> data = JsonDataReader.getTestData(DATA_FILE, "journalEntry");
        String company = getDefaultCompany();
        String today = LocalDate.now().toString();
        String expenseAccount = ensureExpenseLeafAccount(company, data.get("expenseAccountBaseName"));
        String cashAccount = findCashOrBankLeafAccount(company, data.get("cashAccountBaseName"));

        journalEntryPage().attemptCreateUnbalancedEntry(
                expenseAccount, data.get("unbalancedDebit"),
                cashAccount, data.get("unbalancedCredit"),
                today);

        String errorText = journalEntryPage().getErrorDialogText().toLowerCase();
        LOG.info("TC_ACC_013 validation message: {}", errorText);
        Assert.assertTrue(errorText.contains("total debit")
                        || errorText.contains("total credit")
                        || errorText.contains("equal")
                        || errorText.contains("difference"),
                "TC_ACC_013: Expected error stating Total Debit must equal Total Credit, got: " + errorText);
    }

    // =========================================================================
    // Test Cases: Financial Reports (TC_ACC_014 - TC_ACC_019)
    // =========================================================================

    @Test(groups = {"accounting", "smoke", "regression"},
            description = "TC_ACC_014 [MAJOR / P1 - High]: Verify Profit and Loss statement reflects submitted income and expenses")
    @Story("TC_ACC_014 - Profit and Loss Statement")
    @Severity(SeverityLevel.CRITICAL)
    public void testTC_ACC_014_ProfitAndLossReport() {
        Map<String, String> defaults = JsonDataReader.getTestData(DATA_FILE, "defaults");
        Map<String, String> reportData = JsonDataReader.getTestData(DATA_FILE, "reports");
        String company = getDefaultCompany();
        FiscalYearInfo fy = getCurrentFiscalYear(reportData.get("fiscalYear"));
        String today = clampDateToFiscalYear(LocalDate.now().toString(), fy);
        String customer = ensureCustomerExists(defaults.get("customer"));
        String supplier = ensureSupplierExists(defaults.get("supplier"));
        String itemCode = ensureAccountingItemExists(defaults);

        // Seed income and expense vouchers in the active fiscal year.
        salesInvoicePage().createInvoice(customer, today, today, itemCode,
                reportData.get("pnlIncomeQty"), reportData.get("pnlIncomeRate"));
        salesInvoicePage().submitInvoice();
        purchaseInvoicePage().createInvoice(supplier, today, today, itemCode,
                reportData.get("pnlExpenseQty"), reportData.get("pnlExpenseRate"));
        purchaseInvoicePage().submitInvoice();

        accountingReportPage().openProfitAndLoss(company, fy.name, reportData.get("periodicity"));
        List<Map<String, Object>> rows = accountingReportPage().getReportRows();
        Assert.assertFalse(rows.isEmpty(), "TC_ACC_014: Expected Profit and Loss report to return rows.");

        double totalIncome = findFinancialTotal("Total Income (Credit)", "Total Income");
        double totalExpense = findFinancialTotal("Total Expense (Debit)", "Total Expense");
        double netProfit = findFinancialTotal("Profit for the year", "Net Profit");
        LOG.info("TC_ACC_014 P&L ({}): Income={}, Expense={}, NetProfit={}",
                fy.name, totalIncome, totalExpense, netProfit);

        Assert.assertTrue(totalIncome > 0.0,
                "TC_ACC_014: Expected Total Income > 0 after submitting Sales Invoice.");
        // Total Expense can be net negative when Stock Adjustment credits exceed debits.
        Assert.assertTrue(Math.abs(totalExpense) > 0.0,
                "TC_ACC_014: Expected non-zero Total Expense after submitting Purchase Invoice.");
        Assert.assertEquals(netProfit, totalIncome - totalExpense, AMOUNT_DELTA,
                "TC_ACC_014: Expected Net Profit/Loss to equal Total Income minus Total Expense.");
    }

    @Test(groups = {"accounting", "regression"},
            description = "TC_ACC_015 [CRITICAL / P1 - High]: Verify Balance Sheet maintains Assets = Liabilities + Equity")
    @Story("TC_ACC_015 - Balance Sheet accounting equation")
    @Severity(SeverityLevel.CRITICAL)
    public void testTC_ACC_015_BalanceSheetEquation() {
        Map<String, String> jeData = JsonDataReader.getTestData(DATA_FILE, "journalEntry");
        Map<String, String> reportData = JsonDataReader.getTestData(DATA_FILE, "reports");
        String company = getDefaultCompany();
        FiscalYearInfo fy = getCurrentFiscalYear(reportData.get("fiscalYear"));
        String today = clampDateToFiscalYear(LocalDate.now().toString(), fy);

        // Ensure at least one submitted transaction exists in the fiscal year.
        String expenseAccount = ensureExpenseLeafAccount(company, jeData.get("expenseAccountBaseName"));
        String cashAccount = findCashOrBankLeafAccount(company, jeData.get("cashAccountBaseName"));
        journalEntryPage().createAndSubmitBalancedEntry(
                expenseAccount, cashAccount, jeData.get("balancedAmount"), today,
                "TC_ACC_015 balance sheet transaction");

        accountingReportPage().openBalanceSheet(company, fy.name, reportData.get("periodicity"));
        List<Map<String, Object>> rows = accountingReportPage().getReportRows();
        Assert.assertFalse(rows.isEmpty(), "TC_ACC_015: Expected Balance Sheet report to return rows.");

        double totalAssets = findFinancialTotal("Total Asset (Debit)", "Total Asset");
        double totalLiabilities = findFinancialTotal("Total Liability (Credit)", "Total Liability");
        double totalEquity = findFinancialTotal("Total Equity (Credit)", "Total Equity");
        // Before a Period Closing Voucher is posted, current-year net P&L appears in Provisional Profit / Loss (Credit).
        Map<String, Object> provisionalRow = accountingReportPage().findRowByAnyLabelContains(
                "Provisional Profit / Loss", "account_name", "account");
        double provisionalPnl = provisionalRow == null ? 0.0 : extractPeriodOrTotal(provisionalRow);
        double rhs = totalLiabilities + totalEquity + provisionalPnl;
        LOG.info("TC_ACC_015 Balance Sheet ({}): Assets={}, Liabilities={}, Equity={}, ProvisionalPnL={}, RHS={}",
                fy.name, totalAssets, totalLiabilities, totalEquity, provisionalPnl, rhs);

        Assert.assertEquals(totalAssets, rhs, AMOUNT_DELTA,
                "TC_ACC_015: Expected Total Assets to equal Liabilities + Equity (+ Provisional P&L).");
    }

    @Test(groups = {"accounting", "regression"},
            description = "TC_ACC_016 [MAJOR / P1 - High]: Verify Trial Balance closing debit equals closing credit")
    @Story("TC_ACC_016 - Trial Balance totals")
    @Severity(SeverityLevel.CRITICAL)
    public void testTC_ACC_016_TrialBalanceTotals() {
        Map<String, String> jeData = JsonDataReader.getTestData(DATA_FILE, "journalEntry");
        Map<String, String> reportData = JsonDataReader.getTestData(DATA_FILE, "reports");
        String company = getDefaultCompany();
        FiscalYearInfo fy = getCurrentFiscalYear(reportData.get("fiscalYear"));
        String fromDate = clampDateToFiscalYear(reportData.get("trialBalanceFromDate"), fy);
        String toDate = clampDateToFiscalYear(reportData.get("trialBalanceToDate"), fy);
        if (toDate.compareTo(fromDate) < 0) {
            fromDate = fy.startDate;
            toDate = fy.endDate;
        }

        String expenseAccount = ensureExpenseLeafAccount(company, jeData.get("expenseAccountBaseName"));
        String cashAccount = findCashOrBankLeafAccount(company, jeData.get("cashAccountBaseName"));
        journalEntryPage().createAndSubmitBalancedEntry(
                expenseAccount, cashAccount, jeData.get("balancedAmount"), toDate,
                "TC_ACC_016 trial balance transaction");

        accountingReportPage().openTrialBalance(company, fy.name, fromDate, toDate);
        List<Map<String, Object>> rows = accountingReportPage().getReportRows();
        Assert.assertFalse(rows.isEmpty(), "TC_ACC_016: Expected Trial Balance report to return rows.");

        Map<String, Object> totalRow = null;
        for (int i = rows.size() - 1; i >= 0; i--) {
            Map<String, Object> candidate = rows.get(i);
            String label = (String.valueOf(candidate.get("account")) + " "
                    + String.valueOf(candidate.get("account_name"))).toLowerCase().replace("'", "");
            if (label.contains("total")) {
                totalRow = candidate;
                break;
            }
        }
        Assert.assertNotNull(totalRow, "TC_ACC_016: Expected a Total row at the bottom of Trial Balance.");

        double closingDebit = accountingReportPage().asDouble(totalRow.get("closing_debit"));
        double closingCredit = accountingReportPage().asDouble(totalRow.get("closing_credit"));
        LOG.info("TC_ACC_016 Trial Balance ({} to {}): Closing Debit={}, Closing Credit={}",
                fromDate, toDate, closingDebit, closingCredit);
        Assert.assertEquals(closingDebit, closingCredit, AMOUNT_DELTA,
                "TC_ACC_016: Expected Trial Balance Closing Debit to exactly equal Closing Credit.");
    }

    @Test(groups = {"accounting", "regression"},
            description = "TC_ACC_017 [NORMAL / P2 - Medium]: Verify General Ledger filters correctly by Voucher Number")
    @Story("TC_ACC_017 - General Ledger filter by voucher")
    @Severity(SeverityLevel.NORMAL)
    public void testTC_ACC_017_GeneralLedgerFilterByVoucher() {
        Map<String, String> data = JsonDataReader.getTestData(DATA_FILE, "journalEntry");
        String company = getDefaultCompany();
        String today = LocalDate.now().toString();
        String expenseAccount = ensureExpenseLeafAccount(company, data.get("expenseAccountBaseName"));
        String cashAccount = findCashOrBankLeafAccount(company, data.get("cashAccountBaseName"));
        double expectedAmount = Double.parseDouble(data.get("balancedAmount"));

        journalEntryPage().createAndSubmitBalancedEntry(
                expenseAccount, cashAccount, data.get("balancedAmount"), today,
                "TC_ACC_017 GL voucher filter test");
        String voucherNo = journalEntryPage().getDocumentName();
        Assert.assertFalse(voucherNo.isBlank(), "TC_ACC_017: Journal Entry voucher number should not be blank.");

        accountingReportPage().openGeneralLedger(company, today, today, voucherNo, false);
        List<Map<String, Object>> voucherRows = accountingReportPage().getVoucherRows();
        Assert.assertFalse(voucherRows.isEmpty(),
                "TC_ACC_017: Expected General Ledger rows for voucher " + voucherNo);
        for (Map<String, Object> row : voucherRows) {
            Assert.assertEquals(String.valueOf(row.get("voucher_no")), voucherNo,
                    "TC_ACC_017: Returned GL row does not belong to filtered Voucher No: " + row);
        }
        double totalDebit = voucherRows.stream().mapToDouble(r -> accountingReportPage().asDouble(r.get("debit"))).sum();
        double totalCredit = voucherRows.stream().mapToDouble(r -> accountingReportPage().asDouble(r.get("credit"))).sum();
        Assert.assertEquals(totalDebit, expectedAmount, AMOUNT_DELTA,
                "TC_ACC_017: Unexpected Debit total for filtered voucher " + voucherNo);
        Assert.assertEquals(totalCredit, expectedAmount, AMOUNT_DELTA,
                "TC_ACC_017: Unexpected Credit total for filtered voucher " + voucherNo);
    }

    @Test(groups = {"accounting", "regression"},
            description = "TC_ACC_018 [NORMAL / P2 - Medium]: Verify Accounts Receivable report shows unpaid customer invoices")
    @Story("TC_ACC_018 - Accounts Receivable aging")
    @Severity(SeverityLevel.NORMAL)
    public void testTC_ACC_018_AccountsReceivableAging() {
        Map<String, String> defaults = JsonDataReader.getTestData(DATA_FILE, "defaults");
        Map<String, String> reportData = JsonDataReader.getTestData(DATA_FILE, "reports");
        String company = getDefaultCompany();
        String today = LocalDate.now().toString();
        String customer = ensureCustomerExists(defaults.get("customer"));
        String itemCode = ensureAccountingItemExists(defaults);
        double qty = Double.parseDouble(reportData.get("arInvoiceQty"));
        double rate = Double.parseDouble(reportData.get("arInvoiceRate"));
        double expectedAmount = qty * rate;

        salesInvoicePage().createInvoice(customer, today, today, itemCode,
                reportData.get("arInvoiceQty"), reportData.get("arInvoiceRate"));
        salesInvoicePage().submitInvoice();
        String invoiceName = salesInvoicePage().getDocumentName();

        accountingReportPage().openAccountsReceivable(company, today, customer);
        Map<String, Object> matchingRow = accountingReportPage().findRowByFieldContains("voucher_no", invoiceName);
        Assert.assertNotNull(matchingRow,
                "TC_ACC_018: Expected unpaid Sales Invoice '" + invoiceName
                        + "' in Accounts Receivable report for " + customer);
        Assert.assertTrue(String.valueOf(matchingRow.get("party")).contains(customer),
                "TC_ACC_018: Expected row party to match customer " + customer);
        double invoiced = accountingReportPage().extractNumericValue(matchingRow, "invoiced", "invoiced_amount");
        double outstanding = accountingReportPage().extractNumericValue(matchingRow, "outstanding", "outstanding_amount");
        Assert.assertEquals(invoiced, expectedAmount, AMOUNT_DELTA,
                "TC_ACC_018: Unexpected Invoiced Amount for " + invoiceName);
        Assert.assertEquals(outstanding, expectedAmount, AMOUNT_DELTA,
                "TC_ACC_018: Unexpected Outstanding Amount for " + invoiceName);

        double agingSum = accountingReportPage().asDouble(matchingRow.get("range1"))
                + accountingReportPage().asDouble(matchingRow.get("range2"))
                + accountingReportPage().asDouble(matchingRow.get("range3"))
                + accountingReportPage().asDouble(matchingRow.get("range4"))
                + accountingReportPage().asDouble(matchingRow.get("range5"));
        Assert.assertEquals(agingSum, outstanding, AMOUNT_DELTA,
                "TC_ACC_018: Expected aging bucket sum to equal outstanding balance for " + invoiceName);
    }

    @Test(groups = {"accounting", "regression"},
            description = "TC_ACC_019 [NORMAL / P2 - Medium]: Verify Accounts Payable report shows unpaid supplier bills")
    @Story("TC_ACC_019 - Accounts Payable summary")
    @Severity(SeverityLevel.NORMAL)
    public void testTC_ACC_019_AccountsPayableSummary() {
        Map<String, String> defaults = JsonDataReader.getTestData(DATA_FILE, "defaults");
        Map<String, String> reportData = JsonDataReader.getTestData(DATA_FILE, "reports");
        String company = getDefaultCompany();
        String today = LocalDate.now().toString();
        String supplier = ensureSupplierExists(defaults.get("supplier"));
        String itemCode = ensureAccountingItemExists(defaults);
        double qty = Double.parseDouble(reportData.get("apInvoiceQty"));
        double rate = Double.parseDouble(reportData.get("apInvoiceRate"));
        double expectedAmount = qty * rate;

        purchaseInvoicePage().createInvoice(supplier, today, today, itemCode,
                reportData.get("apInvoiceQty"), reportData.get("apInvoiceRate"));
        purchaseInvoicePage().submitInvoice();
        String invoiceName = purchaseInvoicePage().getDocumentName();

        accountingReportPage().openAccountsPayable(company, today, supplier);
        Map<String, Object> matchingRow = accountingReportPage().findRowByFieldContains("voucher_no", invoiceName);
        Assert.assertNotNull(matchingRow,
                "TC_ACC_019: Expected unpaid Purchase Invoice '" + invoiceName
                        + "' in Accounts Payable report for " + supplier);
        Assert.assertTrue(String.valueOf(matchingRow.get("party")).contains(supplier),
                "TC_ACC_019: Expected row party to match supplier " + supplier);
        double invoiced = accountingReportPage().extractNumericValue(matchingRow, "invoiced", "invoiced_amount");
        double outstanding = accountingReportPage().extractNumericValue(matchingRow, "outstanding", "outstanding_amount");
        Assert.assertEquals(invoiced, expectedAmount, AMOUNT_DELTA,
                "TC_ACC_019: Unexpected Invoiced Amount for " + invoiceName);
        Assert.assertEquals(outstanding, expectedAmount, AMOUNT_DELTA,
                "TC_ACC_019: Unexpected Outstanding Amount for " + invoiceName);
    }

    // =========================================================================
    // Test Cases: Accounting Period (TC_ACC_020)
    // =========================================================================

    @Test(groups = {"accounting", "regression"},
            description = "TC_ACC_020 [MAJOR / P2 - Medium]: Verify posting is blocked in a closed Accounting Period")
    @Story("TC_ACC_020 - Closed Accounting Period blocks posting")
    @Severity(SeverityLevel.NORMAL)
    public void testTC_ACC_020_AccountingPeriodBlockPosting() {
        Map<String, String> defaults = JsonDataReader.getTestData(DATA_FILE, "defaults");
        Map<String, String> data = JsonDataReader.getTestData(DATA_FILE, "accountingPeriod");
        String company = getDefaultCompany();
        String customer = ensureCustomerExists(defaults.get("customer"));
        String itemCode = ensureAccountingItemExists(defaults);
        String restrictedDoctype = data.get("restrictedDoctype");

        synchronized (ACCOUNTING_PERIOD_LOCK) {
            ClosedPeriodWindow window = selectPastMonthInActiveFiscalYear();
            String createdPeriodName = null;
            try {
                if (!hasClosedPeriodCovering(company, restrictedDoctype, window.postingDate)) {
                    String periodName = data.get("periodNamePrefix") + "-" + System.currentTimeMillis();
                    createdPeriodName = createClosedAccountingPeriod(
                            periodName, company, window.startDate, window.endDate, restrictedDoctype);
                }

                salesInvoicePage().attemptSubmitInPostingDate(
                        customer,
                        window.postingDate,
                        window.postingDate,
                        itemCode,
                        data.get("itemQty"),
                        data.get("itemRate"));

                String errorText = salesInvoicePage().getErrorDialogText().toLowerCase();
                LOG.info("TC_ACC_020 validation message (postingDate={}): {}", window.postingDate, errorText);
                Assert.assertTrue(errorText.contains("accounting period") || errorText.contains("closed"),
                        "TC_ACC_020: Expected error indicating Accounting Period is closed, got: " + errorText);
            } finally {
                if (createdPeriodName != null) {
                    deleteDocQuietly("Accounting Period", createdPeriodName);
                }
            }
        }
    }

    // =========================================================================
    // Report Parsing Helpers
    // =========================================================================

    private double findFinancialTotal(String rowLabel, String summaryLabel) {
        Map<String, Object> row = accountingReportPage().findRowByAnyLabelContains(
                rowLabel, "account_name", "account");
        if (row != null) {
            return extractPeriodOrTotal(row);
        }
        Double summaryVal = accountingReportPage().findSummaryValue(summaryLabel);
        Assert.assertNotNull(summaryVal,
                "Could not find report row '" + rowLabel + "' or summary '" + summaryLabel + "'.");
        return summaryVal;
    }

    private double extractPeriodOrTotal(Map<String, Object> row) {
        if (row.containsKey("total") && row.get("total") != null) {
            return accountingReportPage().asDouble(row.get("total"));
        }
        // Fallback: pick the last numeric non-metadata column (e.g., yearly period column).
        double lastNumeric = 0.0;
        for (Map.Entry<String, Object> entry : row.entrySet()) {
            String key = entry.getKey();
            if ("indent".equals(key) || "is_group".equals(key) || "has_value".equals(key)
                    || "acc_number".equals(key) || "warn_if_negative".equals(key)) {
                continue;
            }
            if (entry.getValue() instanceof Number) {
                lastNumeric = ((Number) entry.getValue()).doubleValue();
            }
        }
        return lastNumeric;
    }

    private String clampDateToFiscalYear(String candidateDate, FiscalYearInfo fy) {
        if (candidateDate == null || candidateDate.isBlank()) {
            return fy.endDate;
        }
        if (candidateDate.compareTo(fy.startDate) < 0) {
            return fy.startDate;
        }
        if (candidateDate.compareTo(fy.endDate) > 0) {
            return fy.endDate;
        }
        return candidateDate;
    }

    // =========================================================================
    // ERPNext Master Data & Setup Helpers (via authenticated browser context)
    // =========================================================================

    private String getDefaultCompany() {
        Object company = getPage().evaluate(
                "() => (window.frappe && window.frappe.defaults && window.frappe.defaults.get_user_default"
                        + " ? window.frappe.defaults.get_user_default('Company') : '')"
                        + " || (window.frappe && window.frappe.boot && window.frappe.boot.sysdefaults"
                        + " ? window.frappe.boot.sysdefaults.company : '')");
        if (company != null && !company.toString().isBlank()) {
            return company.toString().trim();
        }
        try {
            String url = getBaseUrl() + "/api/resource/Company?fields=" + encode("[\"name\"]") + "&limit_page_length=1";
            APIResponse response = getPage().request().get(url);
            if (response.ok()) {
                JsonNode data = MAPPER.readTree(response.text()).path("data");
                if (data.isArray() && data.size() > 0) {
                    return data.get(0).path("name").asText();
                }
            }
        } catch (Exception e) {
            LOG.warn("Company lookup fallback failed: {}", e.getMessage());
        }
        throw new IllegalStateException("Could not determine default Company in ERPNext.");
    }

    private FiscalYearInfo getCurrentFiscalYear(String fallbackName) {
        String today = LocalDate.now().toString();
        try {
            String filters = "[[\"disabled\",\"=\",0]]";
            String fields = "[\"name\",\"year_start_date\",\"year_end_date\"]";
            String url = getBaseUrl() + "/api/resource/Fiscal%20Year?filters=" + encode(filters)
                    + "&fields=" + encode(fields)
                    + "&order_by=" + encode("year_start_date desc")
                    + "&limit_page_length=20";
            APIResponse response = getPage().request().get(url);
            if (response.ok()) {
                JsonNode data = MAPPER.readTree(response.text()).path("data");
                if (data.isArray() && data.size() > 0) {
                    for (JsonNode fy : data) {
                        String start = fy.path("year_start_date").asText();
                        String end = fy.path("year_end_date").asText();
                        if (today.compareTo(start) >= 0 && today.compareTo(end) <= 0) {
                            return new FiscalYearInfo(fy.path("name").asText(), start, end);
                        }
                    }
                    JsonNode first = data.get(0);
                    return new FiscalYearInfo(
                            first.path("name").asText(),
                            first.path("year_start_date").asText(),
                            first.path("year_end_date").asText());
                }
            }
        } catch (Exception e) {
            LOG.warn("Fiscal Year lookup failed, falling back to '{}': {}", fallbackName, e.getMessage());
        }
        return new FiscalYearInfo(fallbackName, "2026-04-01", "2027-03-31");
    }

    private ClosedPeriodWindow selectPastMonthInActiveFiscalYear() {
        LocalDate today = LocalDate.now();
        try {
            String filters = "[[\"disabled\",\"=\",0]]";
            String fields = "[\"name\",\"year_start_date\",\"year_end_date\"]";
            String url = getBaseUrl() + "/api/resource/Fiscal%20Year?filters=" + encode(filters)
                    + "&fields=" + encode(fields)
                    + "&order_by=" + encode("year_start_date asc")
                    + "&limit_page_length=20";
            APIResponse response = getPage().request().get(url);
            if (response.ok()) {
                JsonNode data = MAPPER.readTree(response.text()).path("data");
                if (data.isArray()) {
                    // Prefer the first full month inside a past active Fiscal Year.
                    for (JsonNode fy : data) {
                        LocalDate fyStart = LocalDate.parse(fy.path("year_start_date").asText());
                        LocalDate fyEnd = LocalDate.parse(fy.path("year_end_date").asText());
                        if (fyEnd.isBefore(today)) {
                            LocalDate monthEnd = fyStart.withDayOfMonth(fyStart.lengthOfMonth());
                            if (monthEnd.isAfter(fyEnd)) {
                                monthEnd = fyEnd;
                            }
                            LocalDate posting = fyStart.plusDays(Math.min(14, fyStart.lengthOfMonth() - 1));
                            return new ClosedPeriodWindow(fyStart.toString(), monthEnd.toString(), posting.toString());
                        }
                    }
                    // Otherwise use the first completed month inside the current Fiscal Year.
                    for (JsonNode fy : data) {
                        LocalDate fyStart = LocalDate.parse(fy.path("year_start_date").asText());
                        LocalDate fyEnd = LocalDate.parse(fy.path("year_end_date").asText());
                        if (!fyStart.isAfter(today) && !fyEnd.isBefore(today)) {
                            LocalDate monthEnd = fyStart.withDayOfMonth(fyStart.lengthOfMonth());
                            if (monthEnd.isBefore(today)) {
                                LocalDate posting = fyStart.plusDays(Math.min(14, fyStart.lengthOfMonth() - 1));
                                return new ClosedPeriodWindow(fyStart.toString(), monthEnd.toString(), posting.toString());
                            }
                            LocalDate yesterday = today.minusDays(1);
                            LocalDate start = yesterday.isBefore(fyStart) ? fyStart : yesterday;
                            return new ClosedPeriodWindow(start.toString(), start.toString(), start.toString());
                        }
                    }
                }
            }
        } catch (Exception e) {
            LOG.warn("Could not inspect Fiscal Years for closed period selection: {}", e.getMessage());
        }
        return new ClosedPeriodWindow("2026-04-01", "2026-04-30", "2026-04-15");
    }

    private boolean hasClosedPeriodCovering(String company, String restrictedDoctype, String postingDate) {
        try {
            String filters = "[[\"company\",\"=\",\"" + escapeJson(company)
                    + "\"],[\"start_date\",\"<=\",\"" + escapeJson(postingDate)
                    + "\"],[\"end_date\",\">=\",\"" + escapeJson(postingDate) + "\"]]";
            String fields = "[\"name\"]";
            String url = getBaseUrl() + "/api/resource/Accounting%20Period?filters=" + encode(filters)
                    + "&fields=" + encode(fields) + "&limit_page_length=10";
            APIResponse response = getPage().request().get(url);
            if (!response.ok()) {
                return false;
            }
            JsonNode periods = MAPPER.readTree(response.text()).path("data");
            if (!periods.isArray()) {
                return false;
            }
            for (JsonNode p : periods) {
                String name = p.path("name").asText();
                APIResponse detailResp = getPage().request().get(getBaseUrl() + "/api/resource/Accounting%20Period/" + encode(name));
                if (!detailResp.ok()) {
                    continue;
                }
                JsonNode closedDocs = MAPPER.readTree(detailResp.text()).path("data").path("closed_documents");
                if (closedDocs.isArray()) {
                    for (JsonNode row : closedDocs) {
                        if (restrictedDoctype.equals(row.path("document_type").asText())
                                && row.path("closed").asInt(0) == 1) {
                            return true;
                        }
                    }
                }
            }
        } catch (Exception e) {
            LOG.warn("Failed checking existing Accounting Periods: {}", e.getMessage());
        }
        return false;
    }

    private String createClosedAccountingPeriod(String periodName, String company,
                                                String startDate, String endDate,
                                                String restrictedDoctype) {
        Map<String, Object> closedRow = new LinkedHashMap<>();
        closedRow.put("document_type", restrictedDoctype);
        closedRow.put("closed", 1);

        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("period_name", periodName);
        payload.put("company", company);
        payload.put("start_date", startDate);
        payload.put("end_date", endDate);
        payload.put("closed_documents", List.of(closedRow));

        JsonNode created = postResource("Accounting Period", payload);
        String name = created.path("name").asText(periodName);
        LOG.info("Created temporary closed Accounting Period '{}' ({} to {}) blocking {}",
                name, startDate, endDate, restrictedDoctype);
        return name;
    }

    private String ensureCustomerExists(String customerName) {
        synchronized (CUSTOMER_LOCK) {
            try {
                JsonNode existing = findSingleDoc("Customer", "customer_name", customerName, "[\"name\",\"disabled\"]");
                if (existing == null) {
                    existing = findSingleDoc("Customer", "name", customerName, "[\"name\",\"disabled\"]");
                }
                if (existing != null) {
                    if (existing.path("disabled").asInt(0) == 1) {
                        throw new IllegalStateException("Customer '" + customerName + "' exists but is disabled.");
                    }
                    return existing.path("name").asText(customerName);
                }

                Map<String, Object> payload = new LinkedHashMap<>();
                payload.put("customer_name", customerName);
                payload.put("customer_type", "Company");
                String customerGroup = findFirstLeafName("Customer Group");
                if (customerGroup != null) {
                    payload.put("customer_group", customerGroup);
                }
                String territory = findFirstLeafName("Territory");
                if (territory != null) {
                    payload.put("territory", territory);
                }

                JsonNode created = postResource("Customer", payload);
                String name = created.path("name").asText(customerName);
                LOG.info("Created prerequisite Customer '{}'", name);
                return name;
            } catch (RuntimeException e) {
                throw e;
            } catch (Exception e) {
                throw new IllegalStateException("Failed to ensure Customer '" + customerName + "'", e);
            }
        }
    }

    private String ensureSupplierExists(String supplierName) {
        synchronized (SUPPLIER_LOCK) {
            try {
                JsonNode existing = findSingleDoc("Supplier", "supplier_name", supplierName, "[\"name\",\"disabled\"]");
                if (existing == null) {
                    existing = findSingleDoc("Supplier", "name", supplierName, "[\"name\",\"disabled\"]");
                }
                if (existing != null) {
                    if (existing.path("disabled").asInt(0) == 1) {
                        throw new IllegalStateException("Supplier '" + supplierName + "' exists but is disabled.");
                    }
                    return existing.path("name").asText(supplierName);
                }

                Map<String, Object> payload = new LinkedHashMap<>();
                payload.put("supplier_name", supplierName);
                payload.put("supplier_type", "Company");
                String supplierGroup = findFirstLeafName("Supplier Group");
                if (supplierGroup != null) {
                    payload.put("supplier_group", supplierGroup);
                }

                JsonNode created = postResource("Supplier", payload);
                String name = created.path("name").asText(supplierName);
                LOG.info("Created prerequisite Supplier '{}'", name);
                return name;
            } catch (RuntimeException e) {
                throw e;
            } catch (Exception e) {
                throw new IllegalStateException("Failed to ensure Supplier '" + supplierName + "'", e);
            }
        }
    }

    private String ensureAccountingItemExists(Map<String, String> defaults) {
        String itemCode = defaults.get("itemCode");
        synchronized (ITEM_LOCK) {
            try {
                JsonNode existing = findSingleDoc("Item", "item_code", itemCode, "[\"name\",\"disabled\"]");
                if (existing == null) {
                    existing = findSingleDoc("Item", "name", itemCode, "[\"name\",\"disabled\"]");
                }
                if (existing != null) {
                    if (existing.path("disabled").asInt(0) == 1) {
                        throw new IllegalStateException("Item '" + itemCode + "' exists but is disabled.");
                    }
                    return existing.path("name").asText(itemCode);
                }

                String itemGroup = resolveLeafItemGroup(defaults.get("itemGroup"), defaults.get("fallbackItemGroup"));
                String uom = resolveUom(defaults.get("uom"));

                Map<String, Object> payload = new LinkedHashMap<>();
                payload.put("item_code", itemCode);
                payload.put("item_name", defaults.get("itemName"));
                payload.put("item_group", itemGroup);
                payload.put("stock_uom", uom);
                // Non-stock service item posts directly to Income/Expense accounts without requiring inventory.
                payload.put("is_stock_item", 0);

                JsonNode created = postResource("Item", payload);
                String name = created.path("name").asText(itemCode);
                LOG.info("Created prerequisite non-stock Item '{}'", name);
                return name;
            } catch (RuntimeException e) {
                throw e;
            } catch (Exception e) {
                throw new IllegalStateException("Failed to ensure Item '" + itemCode + "'", e);
            }
        }
    }

    private String resolveLeafItemGroup(String preferred, String fallback) throws Exception {
        JsonNode pref = findSingleDoc("Item Group", "name", preferred, "[\"name\",\"is_group\"]");
        if (pref != null && pref.path("is_group").asInt(0) == 0) {
            return pref.path("name").asText();
        }
        String firstLeaf = findFirstLeafName("Item Group");
        if (firstLeaf != null) {
            return firstLeaf;
        }
        return fallback != null && !fallback.isBlank() ? fallback : preferred;
    }

    private String resolveUom(String preferred) throws Exception {
        JsonNode existing = findSingleDoc("UOM", "name", preferred, "[\"name\"]");
        if (existing != null) {
            return existing.path("name").asText();
        }
        String url = getBaseUrl() + "/api/resource/UOM?fields=" + encode("[\"name\"]") + "&limit_page_length=1";
        APIResponse response = getPage().request().get(url);
        if (response.ok()) {
            JsonNode data = MAPPER.readTree(response.text()).path("data");
            if (data.isArray() && data.size() > 0) {
                return data.get(0).path("name").asText(preferred);
            }
        }
        return preferred;
    }

    private TaxTemplateInfo ensureSalesTaxTemplate(String company, String templatePrefix,
                                                   String taxAccountBaseName, double taxRate) {
        synchronized (TAX_TEMPLATE_LOCK) {
            try {
                // Reuse an existing single-row 'On Net Total' template with the matching tax rate for this company.
                String filters = "[[\"company\",\"=\",\"" + escapeJson(company) + "\"],[\"disabled\",\"=\",0]]";
                String url = getBaseUrl() + "/api/resource/Sales%20Taxes%20and%20Charges%20Template?filters="
                        + encode(filters) + "&fields=" + encode("[\"name\",\"title\"]") + "&limit_page_length=50";
                APIResponse response = getPage().request().get(url);
                if (response.ok()) {
                    JsonNode templates = MAPPER.readTree(response.text()).path("data");
                    if (templates.isArray()) {
                        for (JsonNode tpl : templates) {
                            String tplName = tpl.path("name").asText();
                            APIResponse detail = getPage().request().get(
                                    getBaseUrl() + "/api/resource/Sales%20Taxes%20and%20Charges%20Template/" + encode(tplName));
                            if (!detail.ok()) {
                                continue;
                            }
                            JsonNode taxes = MAPPER.readTree(detail.text()).path("data").path("taxes");
                            if (taxes.isArray() && taxes.size() == 1) {
                                JsonNode row = taxes.get(0);
                                String chargeType = row.path("charge_type").asText();
                                double rowRate = row.path("rate").asDouble(-1);
                                if ("On Net Total".equals(chargeType) && Math.abs(rowRate - taxRate) <= 0.01) {
                                    return new TaxTemplateInfo(tplName, row.path("account_head").asText());
                                }
                            }
                        }
                    }
                }

                String taxAccount = ensureTaxLiabilityLeafAccount(company, taxAccountBaseName);
                Map<String, Object> taxRow = new LinkedHashMap<>();
                taxRow.put("charge_type", "On Net Total");
                taxRow.put("account_head", taxAccount);
                taxRow.put("rate", taxRate);
                taxRow.put("description", "GST " + (int) taxRate + "%");

                Map<String, Object> payload = new LinkedHashMap<>();
                payload.put("title", templatePrefix);
                payload.put("company", company);
                payload.put("taxes", List.of(taxRow));

                JsonNode created = postResource("Sales Taxes and Charges Template", payload);
                String createdName = created.path("name").asText();
                LOG.info("Created prerequisite Sales Taxes and Charges Template '{}' ({}%)", createdName, taxRate);
                return new TaxTemplateInfo(createdName, taxAccount);
            } catch (RuntimeException e) {
                throw e;
            } catch (Exception e) {
                throw new IllegalStateException("Failed to ensure Sales Taxes and Charges Template for " + company, e);
            }
        }
    }

    private String ensureTaxLiabilityLeafAccount(String company, String baseName) throws Exception {
        String existingTax = findFirstAccountByTypeAndRootType(company, "Tax", "Liability", false);
        if (existingTax != null) {
            return existingTax;
        }
        String parent = findAccountName(company, "Duties and Taxes", true);
        if (parent == null) {
            parent = findFirstAccountByRootType(company, "Liability", true);
        }
        if (parent == null) {
            throw new IllegalStateException("Could not find Liability parent group for tax account in " + company);
        }
        synchronized (ACCOUNT_LOCK) {
            JsonNode doc = findAccountDoc(company, baseName, false);
            if (doc != null) {
                return doc.path("name").asText();
            }
            Map<String, Object> payload = new LinkedHashMap<>();
            payload.put("account_name", baseName);
            payload.put("parent_account", parent);
            payload.put("company", company);
            payload.put("is_group", 0);
            payload.put("account_type", "Tax");
            JsonNode created = postResource("Account", payload);
            return created.path("name").asText();
        }
    }

    private String ensureExpenseLeafAccount(String company, String preferredBaseName) {
        synchronized (ACCOUNT_LOCK) {
            try {
                String existing = findAccountName(company, preferredBaseName, false);
                if (existing != null) {
                    return existing;
                }
                String parent = findAccountName(company, "Indirect Expenses", true);
                if (parent == null) {
                    parent = findFirstAccountByRootType(company, "Expense", true);
                }
                if (parent != null) {
                    Map<String, Object> payload = new LinkedHashMap<>();
                    payload.put("account_name", preferredBaseName);
                    payload.put("parent_account", parent);
                    payload.put("company", company);
                    payload.put("is_group", 0);
                    payload.put("account_type", "Expense Account");
                    JsonNode created = postResource("Account", payload);
                    String name = created.path("name").asText();
                    LOG.info("Created prerequisite Expense leaf account '{}'", name);
                    return name;
                }
                String anyExpenseLeaf = findFirstAccountByRootType(company, "Expense", false);
                if (anyExpenseLeaf != null) {
                    return anyExpenseLeaf;
                }
                throw new IllegalStateException("No Expense leaf account found or created for company " + company);
            } catch (RuntimeException e) {
                throw e;
            } catch (Exception e) {
                throw new IllegalStateException("Failed to ensure Expense account for " + company, e);
            }
        }
    }

    private String findCashOrBankLeafAccount(String company, String preferredBaseName) {
        try {
            String cash = findFirstAccountByType(company, "Cash", false);
            if (cash != null) {
                return cash;
            }
            String byName = findAccountName(company, preferredBaseName, false);
            if (byName != null) {
                return byName;
            }
            String bank = findFirstAccountByType(company, "Bank", false);
            if (bank != null) {
                return bank;
            }
        } catch (Exception e) {
            LOG.warn("Cash/Bank account lookup failed: {}", e.getMessage());
        }
        throw new IllegalStateException("Could not find a Cash or Bank leaf account for company " + company);
    }

    private String resolveModeOfPayment(String company, String preferredMode, String fallbackMode) {
        List<String> candidates = new ArrayList<>();
        if (preferredMode != null && !preferredMode.isBlank()) {
            candidates.add(preferredMode);
        }
        if (fallbackMode != null && !fallbackMode.isBlank() && !fallbackMode.equals(preferredMode)) {
            candidates.add(fallbackMode);
        }
        for (String mode : candidates) {
            if (modeOfPaymentHasCompanyAccount(mode, company)) {
                return mode;
            }
        }
        try {
            String url = getBaseUrl() + "/api/resource/Mode%20of%20Payment?fields="
                    + encode("[\"name\"]") + "&limit_page_length=25";
            APIResponse response = getPage().request().get(url);
            if (response.ok()) {
                JsonNode data = MAPPER.readTree(response.text()).path("data");
                if (data.isArray()) {
                    for (JsonNode row : data) {
                        String name = row.path("name").asText();
                        if (modeOfPaymentHasCompanyAccount(name, company)) {
                            return name;
                        }
                    }
                }
            }
        } catch (Exception e) {
            LOG.warn("Mode of Payment scan failed: {}", e.getMessage());
        }
        throw new IllegalStateException("No Mode of Payment with a configured account found for company " + company);
    }

    private boolean modeOfPaymentHasCompanyAccount(String modeName, String company) {
        try {
            APIResponse response = getPage().request().get(
                    getBaseUrl() + "/api/resource/Mode%20of%20Payment/" + encode(modeName));
            if (!response.ok()) {
                return false;
            }
            JsonNode accounts = MAPPER.readTree(response.text()).path("data").path("accounts");
            if (accounts.isArray()) {
                for (JsonNode acc : accounts) {
                    if (company.equals(acc.path("company").asText())
                            && !acc.path("default_account").asText("").isBlank()) {
                        return true;
                    }
                }
            }
        } catch (Exception e) {
            LOG.debug("Mode of Payment check failed for '{}': {}", modeName, e.getMessage());
        }
        return false;
    }

    private String findAccountName(String company, String baseName, boolean isGroup) {
        JsonNode doc = findAccountDoc(company, baseName, isGroup);
        return doc == null ? null : doc.path("name").asText(null);
    }

    private JsonNode findAccountDoc(String company, String baseName, boolean isGroup) {
        try {
            int groupFlag = isGroup ? 1 : 0;
            String exactFilters = "[[\"company\",\"=\",\"" + escapeJson(company)
                    + "\"],[\"account_name\",\"=\",\"" + escapeJson(baseName)
                    + "\"],[\"is_group\",\"=\"," + groupFlag + "]]";
            String fields = "[\"name\",\"account_name\",\"parent_account\",\"account_type\",\"is_group\"]";
            JsonNode exact = queryFirst("Account", exactFilters, fields);
            if (exact != null) {
                return exact;
            }
            String likeFilters = "[[\"company\",\"=\",\"" + escapeJson(company)
                    + "\"],[\"name\",\"like\",\"%" + escapeJson(baseName)
                    + "%\"],[\"is_group\",\"=\"," + groupFlag + "]]";
            return queryFirst("Account", likeFilters, fields);
        } catch (Exception e) {
            throw new IllegalStateException("Account lookup failed for '" + baseName + "' in " + company, e);
        }
    }

    private String findFirstAccountByType(String company, String accountType, boolean isGroup) throws Exception {
        String filters = "[[\"company\",\"=\",\"" + escapeJson(company)
                + "\"],[\"account_type\",\"=\",\"" + escapeJson(accountType)
                + "\"],[\"is_group\",\"=\"," + (isGroup ? 1 : 0) + "]]";
        JsonNode doc = queryFirst("Account", filters, "[\"name\"]");
        return doc == null ? null : doc.path("name").asText(null);
    }

    private String findFirstAccountByTypeAndRootType(String company, String accountType,
                                                     String rootType, boolean isGroup) throws Exception {
        String filters = "[[\"company\",\"=\",\"" + escapeJson(company)
                + "\"],[\"account_type\",\"=\",\"" + escapeJson(accountType)
                + "\"],[\"root_type\",\"=\",\"" + escapeJson(rootType)
                + "\"],[\"is_group\",\"=\"," + (isGroup ? 1 : 0) + "]]";
        JsonNode doc = queryFirst("Account", filters, "[\"name\"]");
        return doc == null ? null : doc.path("name").asText(null);
    }

    private String findFirstAccountByRootType(String company, String rootType, boolean isGroup) throws Exception {
        String filters = "[[\"company\",\"=\",\"" + escapeJson(company)
                + "\"],[\"root_type\",\"=\",\"" + escapeJson(rootType)
                + "\"],[\"is_group\",\"=\"," + (isGroup ? 1 : 0) + "]]";
        JsonNode doc = queryFirst("Account", filters, "[\"name\"]");
        return doc == null ? null : doc.path("name").asText(null);
    }

    private String findFirstLeafName(String doctype) throws Exception {
        JsonNode doc = queryFirst(doctype, "[[\"is_group\",\"=\",0]]", "[\"name\"]");
        return doc == null ? null : doc.path("name").asText(null);
    }

    private JsonNode findSingleDoc(String doctype, String field, String value, String fieldsJson) throws Exception {
        String filters = "[[\"" + escapeJson(field) + "\",\"=\",\"" + escapeJson(value) + "\"]]";
        return queryFirst(doctype, filters, fieldsJson);
    }

    private JsonNode queryFirst(String doctype, String filtersJson, String fieldsJson) throws Exception {
        String url = getBaseUrl() + "/api/resource/" + encode(doctype)
                + "?filters=" + encode(filtersJson)
                + "&fields=" + encode(fieldsJson)
                + "&limit_page_length=1";
        APIResponse response = getPage().request().get(url);
        if (!response.ok()) {
            throw new IllegalStateException(doctype + " lookup failed (HTTP " + response.status() + "): " + response.text());
        }
        JsonNode data = MAPPER.readTree(response.text()).path("data");
        return data.isArray() && data.size() > 0 ? data.get(0) : null;
    }

    private JsonNode postResource(String doctype, Map<String, Object> payload) {
        try {
            RequestOptions options = RequestOptions.create()
                    .setHeader("Accept", "application/json")
                    .setHeader("Content-Type", "application/json")
                    .setData(MAPPER.writeValueAsString(payload));
            attachCsrfToken(options);

            APIResponse response = getPage().request().post(getBaseUrl() + "/api/resource/" + encode(doctype), options);
            if (!response.ok()) {
                throw new IllegalStateException("Failed to create " + doctype
                        + " (HTTP " + response.status() + "): " + response.text());
            }
            return MAPPER.readTree(response.text()).path("data");
        } catch (RuntimeException e) {
            throw e;
        } catch (Exception e) {
            throw new IllegalStateException("Failed to create " + doctype, e);
        }
    }

    private void deleteDocQuietly(String doctype, String name) {
        try {
            RequestOptions options = RequestOptions.create()
                    .setHeader("Accept", "application/json");
            attachCsrfToken(options);
            APIResponse response = getPage().request().delete(
                    getBaseUrl() + "/api/resource/" + encode(doctype) + "/" + encode(name), options);
            if (response.ok()) {
                LOG.info("Deleted temporary {} '{}'", doctype, name);
            } else {
                LOG.warn("Could not delete temporary {} '{}' (HTTP {}): {}",
                        doctype, name, response.status(), response.text());
            }
        } catch (Exception e) {
            LOG.warn("Cleanup error deleting {} '{}': {}", doctype, name, e.getMessage());
        }
    }

    private void attachCsrfToken(RequestOptions options) {
        Object csrf = getPage().evaluate(
                "() => window.frappe && window.frappe.csrf_token ? window.frappe.csrf_token : ''");
        if (csrf != null && !csrf.toString().isBlank()) {
            options.setHeader("X-Frappe-CSRF-Token", csrf.toString());
        }
    }

    private String getBaseUrl() {
        String baseUrl = ConfigReader.getBaseUrl();
        return baseUrl.endsWith("/") ? baseUrl.substring(0, baseUrl.length() - 1) : baseUrl;
    }

    private String encode(String value) {
        return URLEncoder.encode(value, StandardCharsets.UTF_8).replace("+", "%20");
    }

    private String escapeJson(String value) {
        return value.replace("\\", "\\\\").replace("\"", "\\\"");
    }

    private static final class FiscalYearInfo {
        final String name;
        final String startDate;
        final String endDate;

        FiscalYearInfo(String name, String startDate, String endDate) {
            this.name = name;
            this.startDate = startDate;
            this.endDate = endDate;
        }
    }

    private static final class ClosedPeriodWindow {
        final String startDate;
        final String endDate;
        final String postingDate;

        ClosedPeriodWindow(String startDate, String endDate, String postingDate) {
            this.startDate = startDate;
            this.endDate = endDate;
            this.postingDate = postingDate;
        }
    }

    private static final class TaxTemplateInfo {
        final String templateName;
        final String taxAccount;

        TaxTemplateInfo(String templateName, String taxAccount) {
            this.templateName = templateName;
            this.taxAccount = taxAccount;
        }
    }
}
