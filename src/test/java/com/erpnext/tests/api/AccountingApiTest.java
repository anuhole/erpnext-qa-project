package com.erpnext.tests.api;

import com.erpnext.api.ErpNextApiClient;
import com.erpnext.api.ErpNextResponse;
import com.fasterxml.jackson.databind.JsonNode;
import io.qameta.allure.Epic;
import io.qameta.allure.Feature;
import io.qameta.allure.Severity;
import io.qameta.allure.SeverityLevel;
import io.qameta.allure.Story;
import org.testng.Assert;
import org.testng.annotations.BeforeClass;
import org.testng.annotations.Test;

import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Automated API test coverage for ERPNext Accounting module (TC_ACC_01 through TC_ACC_10). */
@Epic("ERPNext")
@Feature("Accounting Module API")
public class AccountingApiTest extends BaseApiTest {
    private String indirectExpensesParent;
    private String cashOrBankAccount;
    private boolean paidToIsBank;
    private String debtorsAccount;
    private String customer;
    private String serviceItemCode;
    private String createdExpenseAccount;
    private String draftJournalEntryName;
    private String submittedJournalEntryName;

    @BeforeClass(alwaysRun = true)
    public void setUpAccountingData() {
        this.indirectExpensesParent = findAccountName("Indirect Expenses", true);
        if (indirectExpensesParent == null) {
            this.indirectExpensesParent = findFirstAccountByRootType("Expense", true);
        }
        Assert.assertNotNull(indirectExpensesParent,
                "Could not find an Expense group account for company " + company);

        this.cashOrBankAccount = findFirstAccountByType("Cash", false);
        if (cashOrBankAccount == null) {
            this.cashOrBankAccount = findAccountName("Cash", false);
        }
        if (cashOrBankAccount == null) {
            this.cashOrBankAccount = findFirstAccountByType("Bank", false);
            this.paidToIsBank = cashOrBankAccount != null;
        }
        Assert.assertNotNull(cashOrBankAccount,
                "Could not find a Cash or Bank leaf account for company " + company);

        this.debtorsAccount = findFirstAccountByType("Receivable", false);
        if (debtorsAccount == null) {
            this.debtorsAccount = findAccountName("Debtors", false);
        }
        Assert.assertNotNull(debtorsAccount,
                "Could not find a Debtors/Receivable leaf account for company " + company);

        this.customer = ensureCustomer("API Accounting Test Co");
        this.serviceItemCode = ensureItem("API-ACC-ITEM-001", "API Accounting Service Item", false);
    }

    @Test(priority = 1, groups = {"api", "accounting", "smoke", "regression"},
            description = "TC_ACC_01 [Positive]: Get list of Accounts")
    @Story("TC_ACC_01 - List Accounts with fields and limit")
    @Severity(SeverityLevel.NORMAL)
    public void testTC_ACC_01_GetListOfAccounts() {
        ErpNextResponse response = api().listResources(
                "Account", null, "[\"name\",\"account_type\",\"is_group\"]", 10);
        assertStatus(response, 200, "TC_ACC_01");

        JsonNode data = response.data();
        Assert.assertTrue(data.isArray() && !data.isEmpty() && data.size() <= 10,
                "TC_ACC_01: Expected 1 to 10 Account records, got: " + data.size());
        JsonNode first = data.get(0);
        Assert.assertTrue(first.has("name"), "TC_ACC_01: Account row should include 'name'.");
        Assert.assertTrue(first.has("account_type"), "TC_ACC_01: Account row should include 'account_type'.");
        Assert.assertTrue(first.has("is_group"), "TC_ACC_01: Account row should include 'is_group'.");
    }

    @Test(priority = 2, groups = {"api", "accounting", "smoke", "regression"},
            description = "TC_ACC_02 [Positive]: Create Account with valid data")
    @Story("TC_ACC_02 - Create valid Account")
    @Severity(SeverityLevel.CRITICAL)
    public void testTC_ACC_02_CreateAccountValid() {
        String accountBaseName = "API Test Expense " + runId;
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("account_name", accountBaseName);
        payload.put("parent_account", indirectExpensesParent);
        payload.put("company", company);
        payload.put("is_group", 0);

        ErpNextResponse response = api().createResource("Account", payload);
        assertStatus(response, 200, "TC_ACC_02");

        String expectedName = accountBaseName + " - " + companyAbbr;
        String actualName = response.data().path("name").asText("");
        Assert.assertEquals(actualName, expectedName,
                "TC_ACC_02: Created Account name should be '<account_name> - <company_abbr>'.");
        this.createdExpenseAccount = actualName;
    }

    @Test(priority = 3, groups = {"api", "accounting", "regression"},
            description = "TC_ACC_03 [Negative]: Create Account with invalid parent account")
    @Story("TC_ACC_03 - Account with invalid parent account")
    @Severity(SeverityLevel.NORMAL)
    public void testTC_ACC_03_CreateAccountInvalidParent() {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("account_name", "Bad Account " + runId);
        payload.put("parent_account", "NoSuchParent");
        payload.put("company", company);

        ErpNextResponse response = api().createResource("Account", payload);
        assertStatus(response, 417, "TC_ACC_03");
        assertErrorMentions(response, "TC_ACC_03", "NoSuchParent", "parent account", "not found", "could not find");
    }

    @Test(priority = 4, dependsOnMethods = {"testTC_ACC_02_CreateAccountValid"},
            groups = {"api", "accounting", "smoke", "regression"},
            description = "TC_ACC_04 [Positive]: Create balanced Journal Entry")
    @Story("TC_ACC_04 - Create balanced Journal Entry")
    @Severity(SeverityLevel.CRITICAL)
    public void testTC_ACC_04_CreateBalancedJournalEntry() {
        Map<String, Object> debitLine = new LinkedHashMap<>();
        debitLine.put("account", cashOrBankAccount);
        debitLine.put("debit_in_account_currency", 1000);

        Map<String, Object> creditLine = new LinkedHashMap<>();
        creditLine.put("account", createdExpenseAccount);
        creditLine.put("credit_in_account_currency", 1000);

        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("voucher_type", "Journal Entry");
        payload.put("posting_date", today);
        payload.put("company", company);
        payload.put("accounts", List.of(debitLine, creditLine));

        ErpNextResponse response = api().createResource("Journal Entry", payload);
        assertStatus(response, 200, "TC_ACC_04");

        JsonNode data = response.data();
        this.draftJournalEntryName = data.path("name").asText("");
        Assert.assertFalse(draftJournalEntryName.isBlank(), "TC_ACC_04: Journal Entry name should be returned.");
        Assert.assertEquals(data.path("docstatus").asInt(-1), 0, "TC_ACC_04: Journal Entry should be Draft (0).");
        Assert.assertEquals(parseDouble(data.path("total_debit")), 1000.0, AMOUNT_DELTA,
                "TC_ACC_04: total_debit should equal 1000.");
        Assert.assertEquals(parseDouble(data.path("total_credit")), 1000.0, AMOUNT_DELTA,
                "TC_ACC_04: total_credit should equal 1000.");
    }

    @Test(priority = 5, dependsOnMethods = {"testTC_ACC_02_CreateAccountValid"},
            groups = {"api", "accounting", "regression"},
            description = "TC_ACC_05 [Negative]: Journal Entry with unequal debit and credit")
    @Story("TC_ACC_05 - Unbalanced Journal Entry rejected")
    @Severity(SeverityLevel.NORMAL)
    public void testTC_ACC_05_CreateUnbalancedJournalEntry() {
        Map<String, Object> debitLine = new LinkedHashMap<>();
        debitLine.put("account", cashOrBankAccount);
        debitLine.put("debit_in_account_currency", 1000);

        Map<String, Object> creditLine = new LinkedHashMap<>();
        creditLine.put("account", createdExpenseAccount);
        creditLine.put("credit_in_account_currency", 500);

        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("voucher_type", "Journal Entry");
        payload.put("posting_date", today);
        payload.put("company", company);
        payload.put("accounts", List.of(debitLine, creditLine));

        ErpNextResponse createResp = api().createResource("Journal Entry", payload);
        assertStatus(createResp, 200, "TC_ACC_05 (create draft unbalanced Journal Entry)");

        JsonNode data = createResp.data();
        String unbalancedDraftName = data.path("name").asText("");
        Assert.assertFalse(unbalancedDraftName.isBlank(),
                "TC_ACC_05: Draft unbalanced Journal Entry name should be returned.");
        try {
            Assert.assertEquals(data.path("docstatus").asInt(-1), 0,
                    "TC_ACC_05: Unbalanced Journal Entry should only be saved as Draft (0).");
            Assert.assertEquals(parseDouble(data.path("difference")), 500.0, AMOUNT_DELTA,
                    "TC_ACC_05: Draft Journal Entry difference should equal 500.");

            ErpNextResponse submitResp = api().submitDoc("Journal Entry", unbalancedDraftName);
            assertStatus(submitResp, 417, "TC_ACC_05 (submit unbalanced Journal Entry)");
            assertErrorMentions(submitResp, "TC_ACC_05", "debit", "credit", "difference", "equal", "balance");
        } finally {
            deleteQuietly("Journal Entry", unbalancedDraftName);
        }
    }

    @Test(priority = 6, dependsOnMethods = {"testTC_ACC_04_CreateBalancedJournalEntry"},
            groups = {"api", "accounting", "smoke", "regression"},
            description = "TC_ACC_06 [Workflow]: Submit Journal Entry")
    @Story("TC_ACC_06 - Submit Journal Entry")
    @Severity(SeverityLevel.CRITICAL)
    public void testTC_ACC_06_SubmitJournalEntry() {
        ErpNextResponse submitResp = api().submitDoc("Journal Entry", draftJournalEntryName);
        assertStatus(submitResp, 200, "TC_ACC_06");

        ErpNextResponse getResp = api().getResource("Journal Entry", draftJournalEntryName);
        assertStatus(getResp, 200, "TC_ACC_06 (GET after submit)");
        Assert.assertEquals(getResp.data().path("docstatus").asInt(-1), 1,
                "TC_ACC_06: Submitted Journal Entry docstatus should be 1.");
        this.submittedJournalEntryName = draftJournalEntryName;
    }

    @Test(priority = 7, dependsOnMethods = {"testTC_ACC_06_SubmitJournalEntry"},
            groups = {"api", "accounting", "regression"},
            description = "TC_ACC_07 [Positive]: Verify GL Entries created on Journal Entry submit")
    @Story("TC_ACC_07 - Verify GL Entries for submitted Journal Entry")
    @Severity(SeverityLevel.CRITICAL)
    public void testTC_ACC_07_VerifyGlEntriesCreated() {
        String filters = "[[\"voucher_no\",\"=\",\"" + ErpNextApiClient.escapeJson(submittedJournalEntryName) + "\"]]";
        String fields = "[\"account\",\"debit\",\"credit\"]";

        ErpNextResponse response = api().listResources("GL Entry", filters, fields, 10);
        assertStatus(response, 200, "TC_ACC_07");

        JsonNode data = response.data();
        Assert.assertTrue(data.isArray() && data.size() == 2,
                "TC_ACC_07: Expected exactly 2 GL Entries for " + submittedJournalEntryName + ", got: " + data);

        boolean foundDebit = false;
        boolean foundCredit = false;
        for (JsonNode row : data) {
            String account = row.path("account").asText();
            double debit = parseDouble(row.path("debit"));
            double credit = parseDouble(row.path("credit"));
            if (cashOrBankAccount.equals(account) && Math.abs(debit - 1000.0) <= AMOUNT_DELTA) {
                foundDebit = true;
            }
            if (createdExpenseAccount.equals(account) && Math.abs(credit - 1000.0) <= AMOUNT_DELTA) {
                foundCredit = true;
            }
        }
        Assert.assertTrue(foundDebit,
                "TC_ACC_07: Expected debit 1000 on '" + cashOrBankAccount + "'. Rows: " + data);
        Assert.assertTrue(foundCredit,
                "TC_ACC_07: Expected credit 1000 on '" + createdExpenseAccount + "'. Rows: " + data);
    }

    @Test(priority = 8, groups = {"api", "accounting", "regression"},
            description = "TC_ACC_08 [Workflow]: Create and submit Payment Entry against Sales Invoice")
    @Story("TC_ACC_08 - Payment Entry against Sales Invoice")
    @Severity(SeverityLevel.CRITICAL)
    public void testTC_ACC_08_CreatePaymentEntryAgainstSalesInvoice() {
        String invoiceName = createSubmittedSalesInvoice(500.0);

        Map<String, Object> payload = buildPaymentEntryPayload(invoiceName, 500.0, 500.0);
        ErpNextResponse createResp = api().createResource("Payment Entry", payload);
        assertStatus(createResp, 200, "TC_ACC_08 (create Payment Entry)");
        String paymentEntryName = createResp.data().path("name").asText("");
        Assert.assertFalse(paymentEntryName.isBlank(), "TC_ACC_08: Payment Entry name should be returned.");

        ErpNextResponse submitResp = api().submitDoc("Payment Entry", paymentEntryName);
        assertStatus(submitResp, 200, "TC_ACC_08 (submit Payment Entry)");

        ErpNextResponse invAfterResp = api().getResource("Sales Invoice", invoiceName);
        assertStatus(invAfterResp, 200, "TC_ACC_08 (GET Sales Invoice after payment)");
        Assert.assertEquals(parseDouble(invAfterResp.data().path("outstanding_amount")), 0.0, AMOUNT_DELTA,
                "TC_ACC_08: Sales Invoice outstanding_amount should reduce to 0 after full payment.");
    }

    @Test(priority = 9, groups = {"api", "accounting", "regression"},
            description = "TC_ACC_09 [Negative]: Payment Entry allocated amount exceeds outstanding")
    @Story("TC_ACC_09 - Over-allocated Payment Entry rejected")
    @Severity(SeverityLevel.NORMAL)
    public void testTC_ACC_09_PaymentEntryExceedsOutstanding() {
        String invoiceName = createSubmittedSalesInvoice(500.0);

        Map<String, Object> payload = buildPaymentEntryPayload(invoiceName, 500.0, 9999.0);
        ErpNextResponse response = api().createResource("Payment Entry", payload);
        assertStatus(response, 417, "TC_ACC_09");
        assertErrorMentions(response, "TC_ACC_09", "allocated", "outstanding", "greater than", "exceed");
    }

    @Test(priority = 10, dependsOnMethods = {"testTC_ACC_06_SubmitJournalEntry"},
            groups = {"api", "accounting", "regression"},
            description = "TC_ACC_10 [Positive]: Run General Ledger report")
    @Story("TC_ACC_10 - Run General Ledger report")
    @Severity(SeverityLevel.NORMAL)
    public void testTC_ACC_10_RunGeneralLedgerReport() {
        LocalDate now = LocalDate.now();
        String fromDate = now.withDayOfMonth(1).toString();
        String toDate = now.withDayOfMonth(now.lengthOfMonth()).toString();
        String filtersJson = "{\"company\":\"" + ErpNextApiClient.escapeJson(company)
                + "\",\"from_date\":\"" + fromDate
                + "\",\"to_date\":\"" + toDate + "\"}";

        Map<String, String> params = new LinkedHashMap<>();
        params.put("report_name", "General Ledger");
        params.put("filters", filtersJson);

        ErpNextResponse response = api().callMethodGet("frappe.desk.query_report.run", params);
        assertStatus(response, 200, "TC_ACC_10");

        JsonNode message = response.message();
        JsonNode columns = message.path("columns");
        JsonNode result = message.path("result");
        Assert.assertTrue(columns.isArray() && !columns.isEmpty(),
                "TC_ACC_10: General Ledger report columns should be non-empty.");
        Assert.assertTrue(result.isArray() && !result.isEmpty(),
                "TC_ACC_10: General Ledger report result rows should be non-empty.");

        boolean foundJournalPosting = false;
        for (JsonNode row : result) {
            if (submittedJournalEntryName.equals(row.path("voucher_no").asText())
                    || row.toString().contains(submittedJournalEntryName)) {
                foundJournalPosting = true;
                break;
            }
        }
        Assert.assertTrue(foundJournalPosting,
                "TC_ACC_10: Expected General Ledger report to include Journal Entry '" + submittedJournalEntryName + "'.");
    }

    private String createSubmittedSalesInvoice(double rate) {
        Map<String, Object> itemRow = new LinkedHashMap<>();
        itemRow.put("item_code", serviceItemCode);
        itemRow.put("qty", 1);
        itemRow.put("rate", rate);

        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("customer", customer);
        payload.put("company", company);
        payload.put("posting_date", today);
        payload.put("due_date", today);
        payload.put("is_pos", 0);
        payload.put("update_stock", 0);
        payload.put("debit_to", debtorsAccount);
        payload.put("items", List.of(itemRow));

        ErpNextResponse createResp = api().createResource("Sales Invoice", payload);
        Assert.assertTrue(createResp.isOk(), "Failed to create prerequisite Sales Invoice: " + createResp);
        String invoiceName = createResp.data().path("name").asText("");
        Assert.assertFalse(invoiceName.isBlank(), "Created Sales Invoice name should not be blank.");

        ErpNextResponse submitResp = api().submitDoc("Sales Invoice", invoiceName);
        Assert.assertTrue(submitResp.isOk(), "Failed to submit prerequisite Sales Invoice '" + invoiceName + "': " + submitResp);

        ErpNextResponse getResp = api().getResource("Sales Invoice", invoiceName);
        Assert.assertTrue(getResp.isOk(), "Failed to fetch submitted Sales Invoice '" + invoiceName + "': " + getResp);
        Assert.assertEquals(parseDouble(getResp.data().path("grand_total")), rate, AMOUNT_DELTA,
                "Prerequisite Sales Invoice grand_total should equal " + rate + ".");
        Assert.assertEquals(parseDouble(getResp.data().path("outstanding_amount")), rate, AMOUNT_DELTA,
                "Prerequisite Sales Invoice outstanding_amount should equal " + rate + ".");
        return invoiceName;
    }

    private Map<String, Object> buildPaymentEntryPayload(String invoiceName, double invoiceAmount, double allocatedAmount) {
        Map<String, Object> referenceRow = new LinkedHashMap<>();
        referenceRow.put("reference_doctype", "Sales Invoice");
        referenceRow.put("reference_name", invoiceName);
        referenceRow.put("total_amount", invoiceAmount);
        referenceRow.put("outstanding_amount", invoiceAmount);
        referenceRow.put("allocated_amount", allocatedAmount);

        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("payment_type", "Receive");
        payload.put("party_type", "Customer");
        payload.put("party", customer);
        payload.put("company", company);
        payload.put("posting_date", today);
        payload.put("paid_from", debtorsAccount);
        payload.put("paid_to", cashOrBankAccount);
        payload.put("paid_from_account_currency", companyCurrency);
        payload.put("paid_to_account_currency", companyCurrency);
        payload.put("source_exchange_rate", 1);
        payload.put("target_exchange_rate", 1);
        payload.put("paid_amount", allocatedAmount);
        payload.put("received_amount", allocatedAmount);
        if (paidToIsBank) {
            payload.put("reference_no", "API-REF-" + runId);
            payload.put("reference_date", today);
        }
        payload.put("references", List.of(referenceRow));
        return payload;
    }
}
