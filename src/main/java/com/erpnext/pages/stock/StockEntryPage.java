package com.erpnext.pages.stock;

import com.erpnext.components.*;
import com.microsoft.playwright.Page;

/** Page Object for Stock Entry operations. */
public class StockEntryPage {
    private final Page page;
    private final AwesomebarComponent awesomebar;
    private final FrappeFormComponent form;
    private final ChildTableComponent childTable;
    public StockEntryPage(Page page) {
        this.page = page;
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
        // Set s_warehouse on the child row because the header Default Warehouse section is collapsed by default.
        childTable.selectLinkInCell("items", 0, "item_code", itemCode);
        childTable.selectLinkInCell("items", 0, "s_warehouse", sourceWarehouse);
        childTable.setCellValue("items", 0, "qty", qty);
        form.clickSave();
        form.clickSubmit();
    }
    public void attemptMaterialIssue(String sourceWarehouse, String itemCode, String qty) {
        awesomebar.openNewDoc("Stock Entry");
        form.selectLinkField("stock_entry_type", "Material Issue");
        childTable.selectLinkInCell("items", 0, "item_code", itemCode);
        childTable.selectLinkInCell("items", 0, "s_warehouse", sourceWarehouse);
        childTable.setCellValue("items", 0, "qty", qty);
        form.attemptSave();
        form.waitForSaveOrErrorDialog();
        if (!form.isErrorDialogVisible() && form.isPrimaryActionText("Submit")) {
            form.attemptSubmit();
            form.waitForSaveOrErrorDialog();
        }
    }
    public void createMaterialTransfer(String sourceWarehouse, String targetWarehouse, String itemCode, String qty) {
        awesomebar.openNewDoc("Stock Entry");
        form.selectLinkField("stock_entry_type", "Material Transfer");
        // Set s_warehouse / t_warehouse on the child row because the header Default Warehouse section is collapsed.
        childTable.selectLinkInCell("items", 0, "item_code", itemCode);
        childTable.selectLinkInCell("items", 0, "s_warehouse", sourceWarehouse);
        childTable.selectLinkInCell("items", 0, "t_warehouse", targetWarehouse);
        childTable.setCellValue("items", 0, "qty", qty);
        form.clickSave();
        form.clickSubmit();
    }
    public void cancel() {
        form.clickCancel();
    }
    public String getDocumentName() {
        Object name = page.evaluate("() => window.cur_frm && window.cur_frm.doc ? window.cur_frm.doc.name : ''");
        return name == null ? "" : name.toString().trim();
    }
    public String getErrorDialogText() { return form.getErrorDialogText(); }
    public String getStatus() { return form.getStatusPill(); }
}
