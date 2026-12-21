package com.erpnext.pages.stock;

import com.erpnext.components.AwesomebarComponent;
import com.erpnext.components.FrappeFormComponent;
import com.erpnext.config.ConfigReader;
import com.erpnext.utils.WaitUtils;
import com.microsoft.playwright.Locator;
import com.microsoft.playwright.Page;

/** Page Object for Item. */
public class ItemPage {
    private final Page page;
    private final AwesomebarComponent awesomebar;
    private final FrappeFormComponent form;

    public ItemPage(Page page) {
        this.page = page;
        awesomebar = new AwesomebarComponent(page);
        form = new FrappeFormComponent(page);
    }

    public void createItem(String itemCode, String itemGroup, String uom, boolean isStockItem) {
        awesomebar.openNewDoc("Item");
        form.fillField("item_code", itemCode);
        form.selectLinkField("item_group", itemGroup);
        form.selectLinkField("stock_uom", uom);
        form.setCheckbox("is_stock_item", isStockItem);
        form.clickSave();
    }

    public void createItem(String itemCode, String itemName, String itemGroup, String uom, boolean isStockItem) {
        awesomebar.openNewDoc("Item");
        form.fillField("item_code", itemCode);
        form.fillField("item_name", itemName);
        form.selectLinkField("item_group", itemGroup);
        form.selectLinkField("stock_uom", uom);
        form.setCheckbox("is_stock_item", isStockItem);
        form.clickSave();
    }

    public void attemptCreateItemWithoutCode(String itemGroup) {
        awesomebar.openNewDoc("Item");
        form.selectLinkField("item_group", itemGroup);
        form.attemptSave();
        form.waitForSaveOrErrorDialog();
    }

    public void reloadCurrentItem() {
        page.reload();
        WaitUtils.waitForNetworkIdle(page);
        WaitUtils.waitForFreezeToDisappear(page);
        WaitUtils.waitForAjax(page);
    }

    public boolean isMaintainStockChecked() {
        Object checked = page.evaluate(
                "() => window.cur_frm && window.cur_frm.doc ? Number(window.cur_frm.doc.is_stock_item) === 1 : null");
        if (checked instanceof Boolean) {
            return (Boolean) checked;
        }
        return page.locator("[data-fieldname='is_stock_item'] input[type='checkbox']").first().isChecked();
    }

    public boolean isItemInList(String itemCode) {
        String baseUrl = ConfigReader.getBaseUrl();
        if (baseUrl.endsWith("/")) {
            baseUrl = baseUrl.substring(0, baseUrl.length() - 1);
        }
        page.navigate(baseUrl + "/desk/item/view/list");
        WaitUtils.waitForNetworkIdle(page);
        WaitUtils.waitForFreezeToDisappear(page);
        WaitUtils.waitForAjax(page);
        page.locator(".list-row-container, .list-row, .result").first().waitFor();
        return page.locator(".list-row-container, .list-row")
                .filter(new Locator.FilterOptions().setHasText(itemCode))
                .count() > 0;
    }

    public String getDocumentName() {
        Object name = page.evaluate("() => window.cur_frm && window.cur_frm.doc ? window.cur_frm.doc.name : ''");
        return name == null ? "" : name.toString().trim();
    }

    public String getErrorDialogText() {
        return form.getErrorDialogText();
    }

    public String getItemTitle() {
        return form.getFormTitle();
    }
}
