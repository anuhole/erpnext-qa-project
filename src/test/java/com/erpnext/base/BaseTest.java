package com.erpnext.base;

import com.erpnext.config.ConfigReader;
import com.erpnext.factory.PlaywrightFactory;
import com.erpnext.pages.LoginPage;
import com.erpnext.pages.accounting.*;
import com.erpnext.pages.buying.*;
import com.erpnext.pages.selling.*;
import com.erpnext.pages.stock.*;
import com.erpnext.utils.WaitUtils;
import com.microsoft.playwright.Page;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.testng.ITestResult;
import org.testng.annotations.*;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;

/** Common Playwright lifecycle and thread-local page objects for TestNG tests. */
public abstract class BaseTest {
    private static final Logger LOG = LoggerFactory.getLogger(BaseTest.class);
    private static final Object AUTH_LOCK = new Object();
    private static final ThreadLocal<PageObjects> PAGE_OBJECTS = new ThreadLocal<>();

    @BeforeSuite(alwaysRun = true)
    public void beforeSuite() {
        ConfigReader.load();
        LOG.info("Suite started against {}", ConfigReader.getBaseUrl());
    }

    @BeforeMethod(alwaysRun = true)
    public void setUp() {
        Path authPath = Paths.get(ConfigReader.getAuthStatePath());
        boolean hasSavedAuth = Files.exists(authPath);
        Page page = PlaywrightFactory.initBrowser(hasSavedAuth);
        PAGE_OBJECTS.set(new PageObjects(page));
        if (hasSavedAuth) {
            page.navigate(ConfigReader.getBaseUrl() + "/desk");
            WaitUtils.waitForNetworkIdle(page);
            loginPage().waitForLoginOrDesk();
            if (!loginPage().isLoggedIn()) {
                synchronized (AUTH_LOCK) {
                    loginPage().login(ConfigReader.getUsername(), ConfigReader.getPassword());
                    PlaywrightFactory.saveStorageState();
                }
            }
        } else {
            synchronized (AUTH_LOCK) {
                loginPage().login(ConfigReader.getUsername(), ConfigReader.getPassword());
                PlaywrightFactory.saveStorageState();
            }
        }
    }

    private PageObjects pages() {
        PageObjects pages = PAGE_OBJECTS.get();
        if (pages == null) {
            throw new IllegalStateException("Page objects are not initialized for current thread.");
        }
        return pages;
    }

    protected LoginPage loginPage() { return pages().loginPage; }
    protected ChartOfAccountsPage chartOfAccountsPage() { return pages().chartOfAccountsPage; }
    protected SalesInvoicePage salesInvoicePage() { return pages().salesInvoicePage; }
    protected PurchaseInvoicePage purchaseInvoicePage() { return pages().purchaseInvoicePage; }
    protected PaymentEntryPage paymentEntryPage() { return pages().paymentEntryPage; }
    protected JournalEntryPage journalEntryPage() { return pages().journalEntryPage; }
    protected AccountingReportPage accountingReportPage() { return pages().accountingReportPage; }
    protected QuotationPage quotationPage() { return pages().quotationPage; }
    protected SalesOrderPage salesOrderPage() { return pages().salesOrderPage; }
    protected DeliveryNotePage deliveryNotePage() { return pages().deliveryNotePage; }
    protected SellingWorkspacePage sellingWorkspacePage() { return pages().sellingWorkspacePage; }
    protected CustomerPage customerPage() { return pages().customerPage; }
    protected MaterialRequestPage materialRequestPage() { return pages().materialRequestPage; }
    protected PurchaseOrderPage purchaseOrderPage() { return pages().purchaseOrderPage; }
    protected PurchaseReceiptPage purchaseReceiptPage() { return pages().purchaseReceiptPage; }
    protected ItemPage itemPage() { return pages().itemPage; }
    protected WarehousePage warehousePage() { return pages().warehousePage; }
    protected StockEntryPage stockEntryPage() { return pages().stockEntryPage; }
    protected StockReconciliationPage stockReconciliationPage() { return pages().stockReconciliationPage; }
    protected StockReportPage stockReportPage() { return pages().stockReportPage; }

    @AfterMethod(alwaysRun = true)
    public void tearDown(ITestResult result) {
        try {
            PlaywrightFactory.closeAll();
        } finally {
            PAGE_OBJECTS.remove();
        }
    }

    @AfterSuite(alwaysRun = true)
    public void afterSuite() { LOG.info("Test suite execution finished."); }

    protected Page getPage() { return PlaywrightFactory.getPage(); }

    private static final class PageObjects {
        final LoginPage loginPage;
        final ChartOfAccountsPage chartOfAccountsPage;
        final SalesInvoicePage salesInvoicePage;
        final PurchaseInvoicePage purchaseInvoicePage;
        final PaymentEntryPage paymentEntryPage;
        final JournalEntryPage journalEntryPage;
        final AccountingReportPage accountingReportPage;
        final QuotationPage quotationPage;
        final SalesOrderPage salesOrderPage;
        final DeliveryNotePage deliveryNotePage;
        final SellingWorkspacePage sellingWorkspacePage;
        final CustomerPage customerPage;
        final MaterialRequestPage materialRequestPage;
        final PurchaseOrderPage purchaseOrderPage;
        final PurchaseReceiptPage purchaseReceiptPage;
        final ItemPage itemPage;
        final WarehousePage warehousePage;
        final StockEntryPage stockEntryPage;
        final StockReconciliationPage stockReconciliationPage;
        final StockReportPage stockReportPage;

        PageObjects(Page page) {
            this.loginPage = new LoginPage(page);
            this.chartOfAccountsPage = new ChartOfAccountsPage(page);
            this.salesInvoicePage = new SalesInvoicePage(page);
            this.purchaseInvoicePage = new PurchaseInvoicePage(page);
            this.paymentEntryPage = new PaymentEntryPage(page);
            this.journalEntryPage = new JournalEntryPage(page);
            this.accountingReportPage = new AccountingReportPage(page);
            this.quotationPage = new QuotationPage(page);
            this.salesOrderPage = new SalesOrderPage(page);
            this.deliveryNotePage = new DeliveryNotePage(page);
            this.sellingWorkspacePage = new SellingWorkspacePage(page);
            this.customerPage = new CustomerPage(page);
            this.materialRequestPage = new MaterialRequestPage(page);
            this.purchaseOrderPage = new PurchaseOrderPage(page);
            this.purchaseReceiptPage = new PurchaseReceiptPage(page);
            this.itemPage = new ItemPage(page);
            this.warehousePage = new WarehousePage(page);
            this.stockEntryPage = new StockEntryPage(page);
            this.stockReconciliationPage = new StockReconciliationPage(page);
            this.stockReportPage = new StockReportPage(page);
        }
    }
}
