package com.erpnext.components;

import com.erpnext.utils.WaitUtils;
import com.microsoft.playwright.Locator;
import com.microsoft.playwright.Page;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Navigation through Frappe's Awesomebar. */
public class AwesomebarComponent {
    private static final Logger LOG = LoggerFactory.getLogger(AwesomebarComponent.class);
    private final Page page;
    private final Locator searchInput;

    public AwesomebarComponent(Page page) {
        this.page = page;
        this.searchInput = page.locator("#navbar-search");
    }

    public void searchAndOpen(String target) {
        LOG.info("Navigating via Awesomebar to: {}", target);
        page.keyboard().press("Control+g");
        searchInput.waitFor();
        searchInput.fill(target);
        page.locator("#awesomplete_list_1 li").first().click();
        WaitUtils.waitForNetworkIdle(page);
        WaitUtils.waitForFreezeToDisappear(page);
    }

    public void openNewDoc(String doctype) { searchAndOpen("New " + doctype); }
}
