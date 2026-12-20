package com.erpnext.pages.buying;

import com.erpnext.components.*;
import com.microsoft.playwright.Page;

/** Page Object for Material Request. */
public class MaterialRequestPage {
    private final AwesomebarComponent awesomebar;
    private final FrappeFormComponent form;
    private final ChildTableComponent childTable;
    public MaterialRequestPage(Page page) {
        awesomebar = new AwesomebarComponent(page);
        form = new FrappeFormComponent(page);
        childTable = new ChildTableComponent(page);
    }
    public void createPurchaseRequest(String requiredByDate, String itemCode, String qty) {
        awesomebar.openNewDoc("Material Request");
        form.selectDropdown("material_request_type", "Purchase");
        form.setDate("schedule_date", requiredByDate);
        childTable.selectLinkInCell("items", 0, "item_code", itemCode);
        childTable.setCellValue("items", 0, "qty", qty);
        form.clickSave();
    }
    public void createMaterialRequest(String purpose, String requiredByDate, String itemCode,
                                      String qty, String targetWarehouse) {
        awesomebar.openNewDoc("Material Request");
        form.selectDropdown("material_request_type", purpose);
        form.setDate("schedule_date", requiredByDate);
        childTable.selectLinkInCell("items", 0, "item_code", itemCode);
        childTable.setCellValue("items", 0, "qty", qty);
        childTable.selectLinkInCell("items", 0, "warehouse", targetWarehouse);
        form.clickSave();
    }
    public void submit() { form.clickSubmit(); }
    public void makePurchaseOrder() { form.clickCreateOption("Purchase Order"); }
    public String getStatus() { return form.getStatusPill(); }
}
