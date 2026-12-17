package com.erpnext.pages.stock;

import com.erpnext.components.AwesomebarComponent;
import com.erpnext.components.FrappeFormComponent;
import com.microsoft.playwright.Page;

/** Page Object for Item. */
public class ItemPage {
    private final AwesomebarComponent awesomebar;
    private final FrappeFormComponent form;
    public ItemPage(Page page) { awesomebar = new AwesomebarComponent(page); form = new FrappeFormComponent(page); }
    public void createItem(String itemCode, String itemGroup, String uom, boolean isStockItem) {
        awesomebar.openNewDoc("Item");
        form.fillField("item_code", itemCode);
        form.selectLinkField("item_group", itemGroup);
        form.selectLinkField("stock_uom", uom);
        form.setCheckbox("is_stock_item", isStockItem);
        form.clickSave();
    }
    public String getItemTitle() { return form.getFormTitle(); }
}
