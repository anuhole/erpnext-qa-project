package com.erpnext.pages.stock;

import com.erpnext.components.*;
import com.microsoft.playwright.Page;

/** Page Object for Stock Entry operations. */
public class StockEntryPage {
    private final AwesomebarComponent awesomebar;
    private final FrappeFormComponent form;
    private final ChildTableComponent childTable;
    public StockEntryPage(Page page) {
        awesomebar = new AwesomebarComponent(page);
        form = new FrappeFormComponent(page);
        childTable = new ChildTableComponent(page);
    }
    public void createMaterialReceipt(String targetWarehouse, String itemCode, String qty, String basicRate) {
        awesomebar.openNewDoc("Stock Entry");
        form.selectLinkField("stock_entry_type", "Material Receipt");
        // Set t_warehouse on the child row because the header Default Warehouse section is collapsed by default.
        childTable.selectLinkInCell("items", 0, "item_code", itemCode);
        childTable.selectLinkInCell("items", 0, "t_warehouse", targetWarehouse);
        childTable.setCellValue("items", 0, "qty", qty);
        childTable.setCellValue("items", 0, "basic_rate", basicRate);
        form.clickSave();
        form.clickSubmit();
    }
    public void createMaterialIssue(String sourceWarehouse, String itemCode, String qty) {
        awesomebar.openNewDoc("Stock Entry");
        form.selectLinkField("stock_entry_type", "Material Issue");
        form.selectLinkField("from_warehouse", sourceWarehouse);
        childTable.selectLinkInCell("items", 0, "item_code", itemCode);
        childTable.setCellValue("items", 0, "qty", qty);
        form.clickSave();
        form.clickSubmit();
    }
    public void createMaterialTransfer(String sourceWarehouse, String targetWarehouse, String itemCode, String qty) {
        awesomebar.openNewDoc("Stock Entry");
        form.selectLinkField("stock_entry_type", "Material Transfer");
        form.selectLinkField("from_warehouse", sourceWarehouse);
        form.selectLinkField("to_warehouse", targetWarehouse);
        childTable.selectLinkInCell("items", 0, "item_code", itemCode);
        childTable.setCellValue("items", 0, "qty", qty);
        form.clickSave();
        form.clickSubmit();
    }
    public String getStatus() { return form.getStatusPill(); }
}
