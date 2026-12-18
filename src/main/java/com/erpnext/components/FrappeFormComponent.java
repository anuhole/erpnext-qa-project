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

    public FrappeFormComponent(Page page) {
        this.page = page;
    }

    public void fillField(String fieldname, String value) {
        LOG.info("Filling field '{}'", fieldname);
        Locator input = page.locator("[data-fieldname='" + fieldname + "'] input").first();
        input.waitFor();
        input.click();
        input.fill(value);
        input.press("Tab");
    }

    public void selectLinkField(String fieldname, String value) {
        LOG.info("Selecting link field '{}' = '{}'", fieldname, value);
        Locator container = page.locator("[data-fieldname='" + fieldname + "']").first();
        Locator input = container.locator("input").first();

        input.waitFor();
        input.click();
        input.fill("");
        input.pressSequentially(value, new Locator.PressSequentiallyOptions().setDelay(30));

        Locator option = container.locator("ul[role='listbox'] [role='option'], ul[role='listbox'] li, ul.awesomplete [role='option'], ul.awesomplete li")
                .filter(new Locator.FilterOptions().setHasText(value))
                .first();
        try {
            option.waitFor(new Locator.WaitForOptions().setTimeout(5000));
            option.click();
        } catch (Exception e) {
            LOG.warn("Dropdown option not clicked for '{}', falling back to Enter", value);
            input.press("Enter");
        }
        WaitUtils.waitForNetworkIdle(page);
    }

    public void selectDropdown(String fieldname, String value) {
        page.locator("[data-fieldname='" + fieldname + "'] select").first().selectOption(value);
    }

    public void setDate(String fieldname, String dateValue) {
        fillField(fieldname, normalizeDateForFrappe(dateValue));
    }

    private String normalizeDateForFrappe(String dateValue) {
        if (dateValue == null) return "";
        String trimmed = dateValue.trim();
        if (trimmed.matches("\\d{4}-\\d{2}-\\d{2}")) {
            Object fmt = page.evaluate("() => window.frappe?.boot?.sysdefaults?.date_format || ''");
            String dateFormat = fmt == null ? "" : fmt.toString().toLowerCase();
            String[] parts = trimmed.split("-");
            if (dateFormat.startsWith("dd-mm-yyyy")) {
                return parts[2] + "-" + parts[1] + "-" + parts[0];
            } else if (dateFormat.startsWith("dd/mm/yyyy")) {
                return parts[2] + "/" + parts[1] + "/" + parts[0];
            } else if (dateFormat.startsWith("mm-dd-yyyy")) {
                return parts[1] + "-" + parts[2] + "-" + parts[0];
            } else if (dateFormat.startsWith("mm/dd/yyyy")) {
                return parts[1] + "/" + parts[2] + "/" + parts[0];
            }
        }
        return trimmed;
    }

    public void setCheckbox(String fieldname, boolean check) {
        Locator checkbox = page.locator("[data-fieldname='" + fieldname + "'] input[type='checkbox']").first();
        if (checkbox.isChecked() != check) {
            checkbox.click();
        }
    }

    public void clickSave() {
        page.keyboard().press("Control+s");
        WaitUtils.waitForFreezeToDisappear(page);
        WaitUtils.waitForNetworkIdle(page);
        WaitUtils.waitForFormNotDirty(page);
    }

    public void attemptSave() {
        LOG.info("Attempting to save form");
        page.keyboard().press("Control+s");
        WaitUtils.waitForFreezeToDisappear(page);
        WaitUtils.waitForNetworkIdle(page);
    }

    public String getErrorDialogText() {
        Locator dialog = page.locator(".modal-dialog .modal-content, .modal-dialog .msgprint, .modal-dialog .modal-body").first();
        dialog.waitFor();
        String text = dialog.innerText().trim();
        LOG.info("Error dialog text: {}", text);
        return text;
    }

    public boolean isErrorDialogVisible() {
        return page.locator(".modal-dialog .msgprint, .modal-dialog .modal-body").first().isVisible();
    }

    public boolean isButtonVisible(String buttonText) {
        return page.locator("button:has-text('" + buttonText + "'):visible").count() > 0;
    }

    public boolean isPrimaryActionText(String expectedText) {
        Locator button = page.locator(".primary-action").first();
        return button.isVisible() && button.innerText().trim().equalsIgnoreCase(expectedText);
    }

    public void clickSubmit() {
        page.locator(".primary-action:has-text('Submit')").first().click();
        Locator yesButton = page.locator(".modal-footer .btn-primary:has-text('Yes'), .modal-footer button:has-text('Yes')").first();
        yesButton.waitFor();
        yesButton.click();
        WaitUtils.waitForFreezeToDisappear(page);
        WaitUtils.waitForNetworkIdle(page);
    }

    public void attemptSubmit() {
        LOG.info("Attempting to submit form");
        page.locator(".primary-action:has-text('Submit')").first().click();
        Locator yesButton = page.locator(".modal-footer .btn-primary:has-text('Yes'), .modal-footer button:has-text('Yes')").first();
        if (yesButton.isVisible()) {
            yesButton.click();
        }
        WaitUtils.waitForFreezeToDisappear(page);
        WaitUtils.waitForNetworkIdle(page);
    }

    public void clickCancel() {
        page.locator("button:has-text('Cancel')").first().click();
        Locator yesButton = page.locator(".modal-footer .btn-primary:has-text('Yes'), .modal-footer button:has-text('Yes')").first();
        yesButton.waitFor();
        yesButton.click();
        WaitUtils.waitForFreezeToDisappear(page);
    }

    public void clickCreateOption(String optionText) {
        page.locator("button:has-text('Create'):visible").first().click();
        Locator menuItem = page.locator("[role='menu'].es-menu [role='menuitem']:has-text('" + optionText + "'), .dropdown-menu a:has-text('" + optionText + "'), .dropdown-menu button:has-text('" + optionText + "')").first();
        menuItem.waitFor();
        menuItem.click();
        WaitUtils.waitForFreezeToDisappear(page);
        WaitUtils.waitForNetworkIdle(page);
    }

    public String getStatusPill() {
        Locator pill = page.locator(".page-head .page-indicator-pill, .page-head [data-testid='page-status'], .page-head .indicator-pill").first();
        pill.waitFor();
        return pill.innerText().trim();
    }

    public String getFormTitle() {
        Locator title = page.locator(".page-head .page-title .es-breadcrumbs__item[aria-current='page'] .es-breadcrumbs__label, .page-head .page-title .es-breadcrumbs__label:visible, .title-text").first();
        title.waitFor();
        return title.innerText().trim();
    }

    public String getFieldValue(String fieldname) {
        Locator field = page.locator("[data-fieldname='" + fieldname + "'] .control-value").first();
        return field.count() > 0 ? field.innerText().trim()
                : page.locator("[data-fieldname='" + fieldname + "'] input").first().inputValue().trim();
    }
}