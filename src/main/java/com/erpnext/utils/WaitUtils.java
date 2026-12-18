package com.erpnext.utils;

import com.microsoft.playwright.Locator;
import com.microsoft.playwright.Page;
import com.microsoft.playwright.options.LoadState;
import com.microsoft.playwright.options.WaitForSelectorState;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Explicit wait helpers for Frappe Desk UI behavior. */
public final class WaitUtils {
    private static final Logger LOG = LoggerFactory.getLogger(WaitUtils.class);
    private WaitUtils() {}

    public static void waitForFreezeToDisappear(Page page) {
        Locator freeze = page.locator("#freeze");
        if (freeze.count() > 0) {
            try {
                freeze.first().waitFor(new Locator.WaitForOptions().setState(WaitForSelectorState.HIDDEN).setTimeout(30000));
            } catch (Exception e) {
                LOG.debug("Freeze overlay wait finished: {}", e.getMessage());
            }
        }
    }

    public static String waitForToast(Page page) {
        Locator alert = page.locator(".es-toast .es-toast__message, .desk-alert").last();
        alert.waitFor(new Locator.WaitForOptions().setState(WaitForSelectorState.VISIBLE));
        return alert.innerText().trim();
    }

    public static void waitForNetworkIdle(Page page) { page.waitForLoadState(LoadState.NETWORKIDLE); }

    public static void waitForFormNotDirty(Page page) {
        page.waitForFunction("() => { const ind = document.querySelector('.page-indicator-pill, [data-testid=\"page-status\"], .indicator-pill.orange'); return !ind || !ind.innerText.includes('Not Saved'); }");
    }
}
