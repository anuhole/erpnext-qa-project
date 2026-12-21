package com.erpnext.tests.stock;

import com.erpnext.base.BaseTest;
import org.testng.Assert;
import org.testng.annotations.Test;

public class StockEntryTest extends BaseTest {
    @Test(groups = {"stock"})
    public void testMaterialReceiptFlow() {
        String itemCode = "STOCK-ITEM-" + System.currentTimeMillis();
        itemPage().createItem(itemCode, "All Item Groups", "Nos", true);
        Assert.assertTrue(itemPage().getItemTitle().contains(itemCode));
        stockEntryPage().createMaterialReceipt("Stores - C", itemCode, "10", "100");
        Assert.assertEquals(stockEntryPage().getStatus(), "Submitted");
    }

    @Test(groups = {"stock"})
    public void testMaterialIssueFlow() {
        String itemCode = "STOCK-ISSUE-" + System.currentTimeMillis();
        itemPage().createItem(itemCode, "Products", "Nos", true);
        stockEntryPage().createMaterialReceipt("Stores - C", itemCode, "5", "100");
        stockEntryPage().createMaterialIssue("Stores - C", itemCode, "1");
        Assert.assertEquals(stockEntryPage().getStatus(), "Submitted");
    }
}
