package com.erpnext.pages.buying;

import com.erpnext.config.ConfigReader;
import com.erpnext.utils.WaitUtils;
import com.microsoft.playwright.Page;
import com.microsoft.playwright.options.WaitUntilState;

/** Page Object for Buying Workspace UI and navigation checks. */
public class BuyingWorkspacePage {
    private final Page page;

    public BuyingWorkspacePage(Page page) {
        this.page = page;
    }

    public long openAndMeasureLoadTime() {
        String baseUrl = ConfigReader.getBaseUrl();
        if (baseUrl.endsWith("/")) {
            baseUrl = baseUrl.substring(0, baseUrl.length() - 1);
        }
        long start = System.currentTimeMillis();
        page.navigate(baseUrl + "/app/buying",
                new Page.NavigateOptions().setWaitUntil(WaitUntilState.DOMCONTENTLOADED).setTimeout(60000));
        WaitUtils.waitForNetworkIdle(page);
        return System.currentTimeMillis() - start;
    }

    public String getPageTitleText() {
        return page.locator(".page-title .title-text, h3.title-text").first().innerText();
    }

    public boolean areCoreNavigationLinksVisible() {
        return page.locator("a:has-text('Material Request'), a:has-text('Purchase Order'), a:has-text('Supplier')").count() > 0;
    }
}
