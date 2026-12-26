package com.erpnext.pages.selling;

import com.erpnext.config.ConfigReader;
import com.erpnext.utils.WaitUtils;
import com.microsoft.playwright.Locator;
import com.microsoft.playwright.Page;
import com.microsoft.playwright.options.WaitUntilState;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Page Object for the ERPNext Selling workspace. */
public class SellingWorkspacePage {
    private static final Logger LOG = LoggerFactory.getLogger(SellingWorkspacePage.class);
    private final Page page;
    private final Locator pageTitle;
    private final Locator customerLink;
    private final Locator quotationLink;
    private final Locator salesOrderLink;
    private final Locator deliveryNoteLink;
    private final Locator salesInvoiceLink;

    public SellingWorkspacePage(Page page) {
        this.page = page;
        pageTitle = page.locator(".page-head .page-title .es-breadcrumbs__item[aria-current='page'] .es-breadcrumbs__label, .page-head .page-title .es-breadcrumbs__label:visible, .title-text, h3").first();
        customerLink = page.locator("a:has-text('Customer')").first();
        quotationLink = page.locator("a:has-text('Quotation')").first();
        salesOrderLink = page.locator("a:has-text('Sales Order')").first();
        deliveryNoteLink = page.locator("a:has-text('Delivery Note')").first();
        salesInvoiceLink = page.locator("a:has-text('Sales Invoice')").first();
    }

    public long openAndMeasureLoadTime() {
        long start = System.currentTimeMillis();
        page.navigate(ConfigReader.getBaseUrl() + "/desk/selling",
                new Page.NavigateOptions().setWaitUntil(WaitUntilState.DOMCONTENTLOADED).setTimeout(60000));
        WaitUtils.waitForNetworkIdle(page);
        WaitUtils.waitForFreezeToDisappear(page);
        salesOrderLink.waitFor();
        long elapsed = System.currentTimeMillis() - start;
        LOG.info("Selling workspace loaded in {} ms", elapsed);
        return elapsed;
    }

    public boolean areCoreNavigationLinksVisible() {
        return customerLink.isVisible()
                && quotationLink.isVisible()
                && salesOrderLink.isVisible()
                && deliveryNoteLink.isVisible()
                && salesInvoiceLink.isVisible();
    }

    public String getPageTitleText() {
        return pageTitle.innerText().trim();
    }

    public void clickSalesOrderLink() {
        salesOrderLink.click();
        WaitUtils.waitForNetworkIdle(page);
        WaitUtils.waitForFreezeToDisappear(page);
    }
}
