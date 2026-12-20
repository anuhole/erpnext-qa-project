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

    public static void waitForAjax(Page page) {
        try {
            page.waitForFunction(
                    "() => (!window.jQuery || window.jQuery.active === 0)"
                            + " && !(window.frappe && window.frappe.request && window.frappe.request.ajax_count > 0)"
                            + " && !(window.cur_frm && window.cur_frm.updating_party_details)",
                    null,
                    new Page.WaitForFunctionOptions().setTimeout(10000));
        } catch (Exception e) {
            LOG.debug("AJAX idle wait finished: {}", e.getMessage());
        }
    }

    public static void waitForFormNotDirty(Page page) {
        page.waitForFunction(
                "() => { const isVisible = el => el.getClientRects().length > 0 && window.getComputedStyle(el).visibility !== 'hidden';"
                        + " const indicators = Array.from(document.querySelectorAll('.page-indicator-pill, [data-testid=\"page-status\"], .indicator-pill.orange')).filter(isVisible);"
                        + " return indicators.every(ind => !ind.innerText.includes('Not Saved')); }");
    }

    public static void waitForSaveOrErrorDialog(Page page) {
        page.waitForFunction(
                "() => { const isVisible = el => el.getClientRects().length > 0 && window.getComputedStyle(el).visibility !== 'hidden';"
                        + " const indicators = Array.from(document.querySelectorAll('.page-indicator-pill, [data-testid=\"page-status\"], .indicator-pill.orange')).filter(isVisible);"
                        + " const saved = indicators.every(ind => !ind.innerText.includes('Not Saved'));"
                        + " const dialogVisible = Array.from(document.querySelectorAll('.modal-dialog .msgprint, .modal-dialog .modal-body')).some(isVisible);"
                        + " return saved || dialogVisible; }");
    }
}
