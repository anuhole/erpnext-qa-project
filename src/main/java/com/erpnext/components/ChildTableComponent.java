package com.erpnext.components;

import com.erpnext.utils.WaitUtils;
import com.microsoft.playwright.Locator;
import com.microsoft.playwright.Page;
import com.microsoft.playwright.PlaywrightException;
import com.microsoft.playwright.TimeoutError;
import com.microsoft.playwright.options.WaitForSelectorState;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Helpers for Frappe child tables. */
public class ChildTableComponent {
    private static final Logger LOG = LoggerFactory.getLogger(ChildTableComponent.class);
    private static final int MAX_CELL_ATTEMPTS = 3;
    private static final double CELL_ACTION_TIMEOUT_MS = 5000.0;
    private static final double OPTION_WAIT_TIMEOUT_MS = 10000.0;
    private final Page page;
    public ChildTableComponent(Page page) { this.page = page; }
    private Locator getTable(String fieldname) { return page.locator("[data-fieldname='" + fieldname + "']").first(); }
    private Locator getRow(String fieldname, int index) { return getTable(fieldname).locator(".grid-body .grid-row").nth(index); }

    public void addRow(String fieldname) { getTable(fieldname).locator("button.grid-add-row").click(); }

    public void setCellValue(String table, int row, String column, String value) {
        LOG.info("Setting {}[{}].{} = '{}'", table, row, column, value);
        WaitUtils.waitForAjax(page);
        for (int attempt = 1; attempt <= MAX_CELL_ATTEMPTS; attempt++) {
            try {
                Locator rowLocator = getRow(table, row);
                Locator input = rowLocator.locator("input[data-fieldname='" + column + "']").first();
                if (input.count() == 0 || !input.isVisible()) {
                    Locator cell = rowLocator.locator("[data-fieldname='" + column + "']").first();
                    scrollCellIntoView(cell);
                    cell.click(new Locator.ClickOptions().setTimeout(CELL_ACTION_TIMEOUT_MS));
                }
                input.waitFor(new Locator.WaitForOptions()
                        .setState(WaitForSelectorState.VISIBLE)
                        .setTimeout(CELL_ACTION_TIMEOUT_MS));
                input.click(new Locator.ClickOptions().setTimeout(CELL_ACTION_TIMEOUT_MS));
                input.fill(value, new Locator.FillOptions().setTimeout(CELL_ACTION_TIMEOUT_MS));
                // Avoid pressing Tab: Frappe Desk auto-appends a blank row when tabbing past the last editable cell.
                input.blur(new Locator.BlurOptions().setTimeout(CELL_ACTION_TIMEOUT_MS));
                WaitUtils.waitForNetworkIdle(page);
                WaitUtils.waitForAjax(page);
                return;
            } catch (PlaywrightException e) {
                if (attempt == MAX_CELL_ATTEMPTS || !isRetryableGridError(e)) {
                    throw e;
                }
                LOG.warn("Retrying {}[{}].{} value entry (attempt {}/{}): {}",
                        table, row, column, attempt + 1, MAX_CELL_ATTEMPTS, e.getMessage());
                dismissLingeringDropdowns();
                WaitUtils.waitForAjax(page);
            }
        }
    }

    public void selectLinkInCell(String table, int row, String column, String value) {
        LOG.info("Selecting link {}[{}].{} = '{}'", table, row, column, value);
        WaitUtils.waitForAjax(page);
        for (int attempt = 1; attempt <= MAX_CELL_ATTEMPTS; attempt++) {
            try {
                Locator tableLocator = getTable(table);
                Locator rowLocator = getRow(table, row);
                Locator input = rowLocator.locator("input[data-fieldname='" + column + "']").first();
                if (input.count() == 0 || !input.isVisible()) {
                    Locator cell = rowLocator.locator("[data-fieldname='" + column + "']").first();
                    scrollCellIntoView(cell);
                    cell.click(new Locator.ClickOptions().setTimeout(CELL_ACTION_TIMEOUT_MS));
                }
                input.waitFor(new Locator.WaitForOptions()
                        .setState(WaitForSelectorState.VISIBLE)
                        .setTimeout(CELL_ACTION_TIMEOUT_MS));
                input.click(new Locator.ClickOptions().setTimeout(CELL_ACTION_TIMEOUT_MS));
                input.fill("", new Locator.FillOptions().setTimeout(CELL_ACTION_TIMEOUT_MS));
                input.pressSequentially(value, new Locator.PressSequentiallyOptions()
                        .setDelay(30)
                        .setTimeout(CELL_ACTION_TIMEOUT_MS));

                String listId = input.getAttribute("aria-owns",
                        new Locator.GetAttributeOptions().setTimeout(CELL_ACTION_TIMEOUT_MS));
                Locator listScope = (listId != null && !listId.isBlank())
                        ? page.locator("#" + listId.trim().split("\\s+")[0])
                        : tableLocator.locator("ul[role='listbox'], ul.awesomplete");
                Locator option = listScope.locator("[role='option'], li")
                        .filter(new Locator.FilterOptions().setHasText(value))
                        .first();
                option.waitFor(new Locator.WaitForOptions()
                        .setState(WaitForSelectorState.VISIBLE)
                        .setTimeout(OPTION_WAIT_TIMEOUT_MS));
                option.click(new Locator.ClickOptions().setTimeout(CELL_ACTION_TIMEOUT_MS));
                WaitUtils.waitForNetworkIdle(page);
                WaitUtils.waitForAjax(page);
                dismissOpenDropdown(listScope, tableLocator, input, table + "[" + row + "]." + column);
                return;
            } catch (PlaywrightException e) {
                if (attempt == MAX_CELL_ATTEMPTS || !isRetryableGridError(e)) {
                    throw e;
                }
                LOG.warn("Retrying {}[{}].{} link selection (attempt {}/{}): {}",
                        table, row, column, attempt + 1, MAX_CELL_ATTEMPTS, e.getMessage());
                dismissLingeringDropdowns();
                WaitUtils.waitForAjax(page);
            }
        }
    }

    private void scrollCellIntoView(Locator cell) {
        try {
            cell.evaluate("el => el.scrollIntoView({ block: 'center', inline: 'nearest' })");
        } catch (PlaywrightException e) {
            LOG.debug("Could not center-scroll child table cell: {}", e.getMessage());
        }
    }

    private void dismissOpenDropdown(Locator listScope, Locator container, Locator input, String label) {
        // Dismiss any still-open (or reopened) dropdown and blur the input so it cannot intercept clicks on lower fields.
        Locator openOptions = listScope.locator("[role='option']:visible, li:visible");
        if (openOptions.count() == 0) {
            openOptions = container.locator("[role='option']:visible, li:visible");
        }
        boolean dropdownOpen = openOptions.count() > 0;
        if (dropdownOpen && page.locator(".modal-dialog:visible").count() == 0) {
            page.keyboard().press("Escape");
        }
        try {
            if (input.count() > 0 && input.isVisible()) {
                input.blur(new Locator.BlurOptions().setTimeout(CELL_ACTION_TIMEOUT_MS));
            }
        } catch (PlaywrightException ignored) {
            LOG.debug("Input for '{}' could not be blurred after selection", label);
        }
        if (dropdownOpen) {
            try {
                openOptions.first().waitFor(new Locator.WaitForOptions()
                        .setState(WaitForSelectorState.HIDDEN)
                        .setTimeout(2000));
            } catch (Exception ignored) {
                LOG.debug("Dropdown for '{}' did not hide immediately after Escape/blur", label);
            }
        }
        WaitUtils.waitForAjax(page);
    }

    private void dismissLingeringDropdowns() {
        Locator openOptions = page.locator(
                "[data-fieldtype='Link'] ul[role='listbox'] [role='option']:visible, "
                        + "[data-fieldtype='Link'] ul.awesomplete li:visible, "
                        + ".awesomplete ul[role='listbox'] [role='option']:visible");
        if (openOptions.count() > 0) {
            if (page.locator(".modal-dialog:visible").count() == 0) {
                page.keyboard().press("Escape");
            }
            try {
                page.evaluate("() => { if (document.activeElement && typeof document.activeElement.blur === 'function') { document.activeElement.blur(); } }");
            } catch (PlaywrightException ignored) {
                LOG.debug("Could not blur active element while dismissing lingering dropdown");
            }
            try {
                openOptions.first().waitFor(new Locator.WaitForOptions()
                        .setState(WaitForSelectorState.HIDDEN)
                        .setTimeout(2000));
            } catch (Exception ignored) {
                LOG.debug("Lingering dropdown did not hide immediately");
            }
        }
    }

    private boolean isRetryableGridError(PlaywrightException e) {
        String message = e.getMessage();
        return e instanceof TimeoutError
                || (message != null && (message.contains("detached from the DOM")
                || message.contains("Element is not attached")));
    }

    public int getRowCount(String table) { return getTable(table).locator(".grid-body .grid-row").count(); }
    public void deleteRow(String table, int row) {
        getRow(table, row).locator(".btn-open-row").click();
        page.locator(".grid-row-open .grid-delete-row").click();
    }
}
