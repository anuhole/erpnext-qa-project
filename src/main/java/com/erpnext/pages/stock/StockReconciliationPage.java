package com.erpnext.pages.stock;

import com.erpnext.components.AwesomebarComponent;
import com.erpnext.components.ChildTableComponent;
import com.erpnext.components.FrappeFormComponent;
import com.microsoft.playwright.Page;

/** Page Object for the ERPNext Stock Reconciliation doctype. */
public class StockReconciliationPage {
    private final AwesomebarComponent awesomebar;
    private final FrappeFormComponent form;
    private final ChildTableComponent childTable;

    public StockReconciliationPage(Page page) {
        this.awesomebar = new AwesomebarComponent(page);
        this.form = new FrappeFormComponent(page);
        this.childTable = new ChildTableComponent(page);
    }

    public void createAndSubmitReconciliation(String purpose, String itemCode, String warehouse,
                                              String qty, String valuationRate) {
        awesomebar.openNewDoc("Stock Reconciliation");
        form.selectDropdown("purpose", purpose);
        childTable.selectLinkInCell("items", 0, "item_code", itemCode);
        childTable.selectLinkInCell("items", 0, "warehouse", warehouse);
        childTable.setCellValue("items", 0, "qty", qty);
        childTable.setCellValue("items", 0, "valuation_rate", valuationRate);
        form.clickSave();
        form.clickSubmit();
    }

    public String getStatus() {
        return form.getStatusPill();
    }
}
