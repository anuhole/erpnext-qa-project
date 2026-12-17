package com.erpnext.components;

import com.erpnext.utils.WaitUtils;
import com.microsoft.playwright.Locator;
import com.microsoft.playwright.Page;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Helpers for Frappe child tables. */
public class ChildTableComponent {
    private static final Logger LOG = LoggerFactory.getLogger(ChildTableComponent.class);
    private final Page page;
    public ChildTableComponent(Page page) { this.page = page; }
    private Locator getTable(String fieldname) { return page.locator("[data-fieldname='" + fieldname + "']").first(); }
    private Locator getRow(String fieldname, int index) { return getTable(fieldname).locator(".grid-body .grid-row").nth(index); }

    public void addRow(String fieldname) { getTable(fieldname).locator("button.grid-add-row").click(); }

    public void setCellValue(String table, int row, String column, String value) {
        LOG.info("Setting {}[{}].{} = '{}'", table, row, column, value);
        Locator cell = getRow(table, row).locator("[data-fieldname='" + column + "']").first();
        cell.click();
        Locator input = cell.locator("input").first();
        input.fill(value);
        input.press("Tab");
        WaitUtils.waitForNetworkIdle(page);
    }

    public void selectLinkInCell(String table, int row, String column, String value) {
        Locator cell = getRow(table, row).locator("[data-fieldname='" + column + "']").first();
        cell.click();
        Locator input = cell.locator("input").first();
        input.fill(value);
        Locator option = cell.locator("ul[role='listbox'] li").filter(new Locator.FilterOptions().setHasText(value)).first();
        option.waitFor();
        option.click();
        WaitUtils.waitForNetworkIdle(page);
    }

    public int getRowCount(String table) { return getTable(table).locator(".grid-body .grid-row").count(); }
    public void deleteRow(String table, int row) {
        getRow(table, row).locator(".btn-open-row").click();
        page.locator(".grid-row-open .grid-delete-row").click();
    }
}
