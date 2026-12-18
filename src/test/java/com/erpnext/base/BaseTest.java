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

/** Common Playwright lifecycle and page objects for TestNG tests. */
public abstract class BaseTest {
    private static final Logger LOG = LoggerFactory.getLogger(BaseTest.class);
    private static final Object AUTH_LOCK = new Object();
    protected LoginPage loginPage;
    protected SalesInvoicePage salesInvoicePage;
    protected PurchaseInvoicePage purchaseInvoicePage;
    protected PaymentEntryPage paymentEntryPage;
    protected QuotationPage quotationPage;
    protected SalesOrderPage salesOrderPage;
    protected DeliveryNotePage deliveryNotePage;
    protected SellingWorkspacePage sellingWorkspacePage;
    protected CustomerPage customerPage;
    protected MaterialRequestPage materialRequestPage;
    protected PurchaseOrderPage purchaseOrderPage;
    protected PurchaseReceiptPage purchaseReceiptPage;
    protected ItemPage itemPage;
    protected StockEntryPage stockEntryPage;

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
        initPages(page);
        if (hasSavedAuth) {
            page.navigate(ConfigReader.getBaseUrl() + "/desk");
            WaitUtils.waitForNetworkIdle(page);
            page.locator("#login_email, .navbar-home, .desktop-wrapper, #desk-dock").first().waitFor();
            if (!loginPage.isLoggedIn()) {
                synchronized (AUTH_LOCK) {
                    loginPage.login(ConfigReader.getUsername(), ConfigReader.getPassword());
                    PlaywrightFactory.saveStorageState();
                }
            }
        } else {
            synchronized (AUTH_LOCK) {
                loginPage.login(ConfigReader.getUsername(), ConfigReader.getPassword());
                PlaywrightFactory.saveStorageState();
            }
        }
    }

    private void initPages(Page page) {
        loginPage = new LoginPage(page);
        salesInvoicePage = new SalesInvoicePage(page);
        purchaseInvoicePage = new PurchaseInvoicePage(page);
        paymentEntryPage = new PaymentEntryPage(page);
        quotationPage = new QuotationPage(page);
        salesOrderPage = new SalesOrderPage(page);
        deliveryNotePage = new DeliveryNotePage(page);
        sellingWorkspacePage = new SellingWorkspacePage(page);
        customerPage = new CustomerPage(page);
        materialRequestPage = new MaterialRequestPage(page);
        purchaseOrderPage = new PurchaseOrderPage(page);
        purchaseReceiptPage = new PurchaseReceiptPage(page);
        itemPage = new ItemPage(page);
        stockEntryPage = new StockEntryPage(page);
    }

    @AfterMethod(alwaysRun = true)
    public void tearDown(ITestResult result) { PlaywrightFactory.closeAll(); }

    @AfterSuite(alwaysRun = true)
    public void afterSuite() { LOG.info("Test suite execution finished."); }

    protected Page getPage() { return PlaywrightFactory.getPage(); }
}
