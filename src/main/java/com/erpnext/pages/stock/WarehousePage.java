package com.erpnext.pages.stock;

import com.erpnext.components.AwesomebarComponent;
import com.erpnext.components.FrappeFormComponent;
import com.erpnext.config.ConfigReader;
import com.erpnext.utils.WaitUtils;
import com.microsoft.playwright.Page;

/** Page Object for the ERPNext Warehouse doctype. */
public class WarehousePage {
    private final Page page;
    private final AwesomebarComponent awesomebar;
    private final FrappeFormComponent form;

    public WarehousePage(Page page) {
        this.page = page;
        this.awesomebar = new AwesomebarComponent(page);
        this.form = new FrappeFormComponent(page);
    }

    public String createWarehouse(String warehouseName, String parentWarehouse, boolean isGroup) {
        awesomebar.openNewDoc("Warehouse");
        form.fillField("warehouse_name", warehouseName);
        form.selectLinkField("parent_warehouse", parentWarehouse);
        form.setCheckbox("is_group", isGroup);
        form.clickSave();
        return getDocumentName();
    }

    public String getDocumentName() {
        Object name = page.evaluate("() => window.cur_frm && window.cur_frm.doc ? window.cur_frm.doc.name : ''");
        return name == null ? "" : name.toString().trim();
    }

    public String getParentWarehouse() {
        return form.getFieldValue("parent_warehouse");
    }

    public boolean isWarehouseInList(String warehouseDocName) {
        String baseUrl = ConfigReader.getBaseUrl();
        if (baseUrl.endsWith("/")) {
            baseUrl = baseUrl.substring(0, baseUrl.length() - 1);
        }
        page.navigate(baseUrl + "/desk/warehouse/view/list");
        WaitUtils.waitForNetworkIdle(page);
        WaitUtils.waitForFreezeToDisappear(page);
        WaitUtils.waitForAjax(page);
        page.locator(".list-row-container, .list-row, .result").first().waitFor();
        return page.locator(".list-row-container, .list-row")
                .filter(new com.microsoft.playwright.Locator.FilterOptions().setHasText(warehouseDocName))
                .count() > 0;
    }
}
