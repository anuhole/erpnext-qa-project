package com.erpnext.components;

import com.erpnext.utils.WaitUtils;
import com.microsoft.playwright.Locator;
import com.microsoft.playwright.Page;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Helpers for standard Frappe Desk form controls. */
public class FrappeFormComponent {
    private static final Logger LOG = LoggerFactory.getLogger(FrappeFormComponent.class);
    private final Page page;
    public FrappeFormComponent(Page page) { this.page = page; }

    public void fillField(String fieldname, String value) {
        LOG.info("Filling field '{}'", fieldname);
        Locator input = page.locator("[data-fieldname='" + fieldname + "'] input").first();
        input.click();
        input.fill(value);
        input.press("Tab");
    }

    public void selectLinkField(String fieldname, String value) {
        Locator container = page.locator("[data-fieldname='" + fieldname + "']").first();
        Locator input = container.locator("input").first();
        input.click();
        input.fill(value);
        Locator option = container.locator("ul[role='listbox'] li").filter(new Locator.FilterOptions().setHasText(value)).first();
        option.waitFor();
        option.click();
        WaitUtils.waitForNetworkIdle(page);
    }

    public void selectDropdown(String fieldname, String value) {
        page.locator("[data-fieldname='" + fieldname + "'] select").first().selectOption(value);
    }
    public void setDate(String fieldname, String dateValue) { fillField(fieldname, dateValue); }

    public void setCheckbox(String fieldname, boolean check) {
        Locator checkbox = page.locator("[data-fieldname='" + fieldname + "'] input[type='checkbox']").first();
        if (checkbox.isChecked() != check) checkbox.click();
    }

    public void clickSave() {
        page.keyboard().press("Control+s");
        WaitUtils.waitForFreezeToDisappear(page);
        WaitUtils.waitForNetworkIdle(page);
        WaitUtils.waitForFormNotDirty(page);
    }

    public void clickSubmit() {
        page.locator(".primary-action:has-text('Submit')").first().click();
        Locator yesButton = page.locator(".modal-footer .btn-primary:has-text('Yes')").first();
        yesButton.waitFor();
        yesButton.click();
        WaitUtils.waitForFreezeToDisappear(page);
        WaitUtils.waitForNetworkIdle(page);
    }

    public void clickCancel() {
        page.locator("button:has-text('Cancel')").first().click();
        Locator yesButton = page.locator(".modal-footer .btn-primary:has-text('Yes')").first();
        yesButton.waitFor();
        yesButton.click();
        WaitUtils.waitForFreezeToDisappear(page);
    }

    public void clickCreateOption(String optionText) {
        page.locator("button:has-text('Create')").first().click();
        page.locator(".dropdown-menu a:has-text('" + optionText + "')").first().click();
        WaitUtils.waitForFreezeToDisappear(page);
        WaitUtils.waitForNetworkIdle(page);
    }

    public String getStatusPill() { return page.locator(".page-head .indicator-pill").first().innerText().trim(); }
    public String getFormTitle() { return page.locator(".title-text").first().innerText().trim(); }
    public String getFieldValue(String fieldname) {
        Locator field = page.locator("[data-fieldname='" + fieldname + "'] .control-value").first();
        return field.count() > 0 ? field.innerText().trim()
                : page.locator("[data-fieldname='" + fieldname + "'] input").first().inputValue().trim();
    }
}
