package com.erpnext.components;

import com.erpnext.utils.WaitUtils;
import com.microsoft.playwright.Locator;
import com.microsoft.playwright.Page;
import com.microsoft.playwright.options.WaitForSelectorState;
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
        Locator input = page.locator("[data-fieldname='" + fieldname + "'] input:visible").first();
        input.waitFor();
        input.click();
        input.fill(value);
        input.press("Tab");
    }

    public void selectLinkField(String fieldname, String value) {
        LOG.info("Selecting link field '{}' = '{}'", fieldname, value);
        WaitUtils.waitForAjax(page);
        Locator container = page.locator("[data-fieldname='" + fieldname + "']:visible").first();
        Locator input = container.locator("input:visible").first();

        input.waitFor();
        input.click();
        input.fill("");
        input.pressSequentially(value, new Locator.PressSequentiallyOptions().setDelay(30));

        String listId = input.getAttribute("aria-owns");
        Locator listScope = (listId != null && !listId.isBlank())
                ? page.locator("#" + listId.trim().split("\\s+")[0])
                : container.locator("ul[role='listbox'], ul.awesomplete");
        Locator option = listScope.locator("[role='option'], li")
                .filter(new Locator.FilterOptions().setHasText(value))
                .first();
        try {
            option.waitFor(new Locator.WaitForOptions().setTimeout(8000));
            option.click();
        } catch (Exception e) {
            LOG.warn("Dropdown option not clicked for '{}', falling back to Enter", value);
            input.press("Enter");
        }
        WaitUtils.waitForNetworkIdle(page);
        WaitUtils.waitForAjax(page);

        // Dismiss any still-open (or reopened) dropdown and blur the input so it cannot intercept clicks on lower fields.
        Locator openOptions = listScope.locator("[role='option']:visible, li:visible");
        if (openOptions.count() == 0) {
            openOptions = container.locator("[role='option']:visible, li:visible");
        }
        boolean dropdownOpen = openOptions.count() > 0;
        if (dropdownOpen) {
            page.keyboard().press("Escape");
        }
        input.blur();
        if (dropdownOpen) {
            try {
                openOptions.first().waitFor(new Locator.WaitForOptions()
                        .setState(WaitForSelectorState.HIDDEN)
                        .setTimeout(2000));
            } catch (Exception ignored) {
                LOG.debug("Dropdown for '{}' did not hide immediately after Escape/blur", fieldname);
            }
        }
        WaitUtils.waitForAjax(page);
    }

    public void selectDropdown(String fieldname, String value) {
        page.locator("[data-fieldname='" + fieldname + "'] select:visible").first().selectOption(value);
    }

    public void setDate(String fieldname, String dateValue) {
        LOG.info("Setting date field '{}' = '{}'", fieldname, dateValue);
        dismissDatePickers();
        Locator input = page.locator("[data-fieldname='" + fieldname + "'] input:visible").first();
        input.waitFor();
        input.fill(normalizeDateForFrappe(dateValue));
        input.dispatchEvent("change");
        input.press("Escape");
        // Avoid pressing Tab: on Invoices it jumps into posting_time and opens the floating timepicker over due_date.
        input.blur();
        dismissDatePickers();
        WaitUtils.waitForAjax(page);
    }

    private void dismissDatePickers() {
        page.evaluate("() => {"
                + " const container = document.getElementById('datepickers-container');"
                + " if (container) {"
                + "   container.querySelectorAll('.datepicker.active').forEach(el => el.classList.remove('active'));"
                + " }"
                + "}");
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
        WaitUtils.waitForAjax(page);
        WaitUtils.waitForFormNotDirty(page);
    }

    public void attemptSave() {
        LOG.info("Attempting to save form");
        page.keyboard().press("Control+s");
        WaitUtils.waitForFreezeToDisappear(page);
        WaitUtils.waitForNetworkIdle(page);
        WaitUtils.waitForAjax(page);
    }

    public void waitForSaveOrErrorDialog() {
        WaitUtils.waitForSaveOrErrorDialog(page);
    }

    public String getErrorDialogText() {
        Locator dialog = page.locator(".modal-dialog .modal-content:visible, .modal-dialog .msgprint:visible, .modal-dialog .modal-body:visible").first();
        dialog.waitFor();
        String text = dialog.innerText().trim();
        LOG.info("Error dialog text: {}", text);
        return text;
    }

    public boolean isErrorDialogVisible() {
        return page.locator(".modal-dialog .msgprint:visible, .modal-dialog .modal-body:visible").count() > 0;
    }

    public boolean isButtonVisible(String buttonText) {
        return page.locator("button:has-text('" + buttonText + "'):visible").count() > 0;
    }

    public boolean isPrimaryActionText(String expectedText) {
        Locator button = page.locator(".primary-action:visible").first();
        return button.count() > 0 && button.isVisible() && button.innerText().trim().equalsIgnoreCase(expectedText);
    }

    public void clickSubmit() {
        page.locator(".primary-action:has-text('Submit'):visible").first().click();
        Locator yesButton = page.locator(".modal-footer .btn-primary:has-text('Yes'):visible, .modal-footer button:has-text('Yes'):visible").first();
        yesButton.waitFor();
        yesButton.click();
        WaitUtils.waitForFreezeToDisappear(page);
        WaitUtils.waitForNetworkIdle(page);
        WaitUtils.waitForAjax(page);
    }

    public void attemptSubmit() {
        LOG.info("Attempting to submit form");
        page.locator(".primary-action:has-text('Submit'):visible").first().click();
        Locator yesButton = page.locator(".modal-footer .btn-primary:has-text('Yes'):visible, .modal-footer button:has-text('Yes'):visible").first();
        try {
            yesButton.waitFor(new Locator.WaitForOptions().setTimeout(5000));
            yesButton.click();
            yesButton.waitFor(new Locator.WaitForOptions()
                    .setState(WaitForSelectorState.HIDDEN)
                    .setTimeout(5000));
        } catch (Exception e) {
            LOG.debug("No submit confirmation dialog completed: {}", e.getMessage());
        }
        WaitUtils.waitForFreezeToDisappear(page);
        WaitUtils.waitForNetworkIdle(page);
        WaitUtils.waitForAjax(page);
    }

    public void clickCancel() {
        page.locator("button:has-text('Cancel'):visible").first().click();
        Locator yesButton = page.locator(".modal-footer .btn-primary:has-text('Yes'):visible, .modal-footer button:has-text('Yes'):visible").first();
        yesButton.waitFor();
        yesButton.click();
        WaitUtils.waitForFreezeToDisappear(page);
        WaitUtils.waitForAjax(page);
    }

    public void clickCreateOption(String optionText) {
        Locator createButton = page.locator(
                ".primary-action:has-text('Create'):visible, button:has-text('Create'):visible")
                .first();
        createButton.waitFor();

        for (int attempt = 0; attempt < 3; attempt++) {
            createButton.click();
            page.waitForTimeout(300);

            Locator visibleMenuItem = page.locator(
                    "[role='menu'].es-menu [role='menuitem']:visible, "
                    + "[role='menu']:visible [role='menuitem']:visible, "
                    + ".dropdown-menu:visible a, .dropdown-menu:visible button")
                    .filter(new Locator.FilterOptions().setHasText(optionText))
                    .first();
            if (visibleMenuItem.count() > 0 && visibleMenuItem.isVisible()) {
                visibleMenuItem.click();
                WaitUtils.waitForFreezeToDisappear(page);
                WaitUtils.waitForNetworkIdle(page);
                WaitUtils.waitForAjax(page);
                return;
            }
        }

        Locator attachedMenuItem = page.locator(
                "[role='menu'].es-menu [role='menuitem'], "
                + "[role='menu'] [role='menuitem'], "
                + ".dropdown-menu a, .dropdown-menu button")
                .filter(new Locator.FilterOptions().setHasText(optionText))
                .first();
        if (attachedMenuItem.count() == 0) {
            throw new IllegalStateException("Create menu option not found: " + optionText);
        }
        attachedMenuItem.click(new Locator.ClickOptions().setForce(true));
        WaitUtils.waitForFreezeToDisappear(page);
        WaitUtils.waitForNetworkIdle(page);
        WaitUtils.waitForAjax(page);
    }

    public String getStatusPill() {
        Locator pill = page.locator(".page-head .page-indicator-pill:visible, .page-head [data-testid='page-status']:visible, .page-head .indicator-pill:visible").first();
        pill.waitFor();
        return pill.innerText().trim();
    }

    public String getFormTitle() {
        Locator anyTitle = page.locator(
                ".page-head .page-title .es-breadcrumbs__item[aria-current='page'] .es-breadcrumbs__label:visible, "
                        + ".page-head .page-title .es-breadcrumbs__label:visible, "
                        + ".title-text:visible").first();
        anyTitle.waitFor();

        // Prefer the active page breadcrumb instead of .first() across the union selector, which picks the doctype breadcrumb.
        Locator currentBreadcrumb = page.locator(
                ".page-head .page-title .es-breadcrumbs__item[aria-current='page'] .es-breadcrumbs__label:visible").last();
        if (currentBreadcrumb.count() > 0) {
            return currentBreadcrumb.innerText().trim();
        }
        Locator breadcrumbLabels = page.locator(".page-head .page-title .es-breadcrumbs__label:visible");
        if (breadcrumbLabels.count() > 0) {
            return breadcrumbLabels.last().innerText().trim();
        }
        return page.locator(".title-text:visible").first().innerText().trim();
    }

    public String getFieldValue(String fieldname) {
        Locator visibleValue = page.locator("[data-fieldname='" + fieldname + "'] .control-value:visible").first();
        if (visibleValue.count() > 0) {
            return visibleValue.innerText().trim();
        }
        Locator visibleInput = page.locator("[data-fieldname='" + fieldname + "'] input:visible").first();
        if (visibleInput.count() > 0) {
            return visibleInput.inputValue().trim();
        }
        // Saved docs like Customer may open on Overview while the field stays in the inactive Details tab.
        Object docValue = page.evaluate(
                "fn => window.cur_frm && window.cur_frm.doc && window.cur_frm.doc[fn] != null ? String(window.cur_frm.doc[fn]) : null",
                fieldname);
        if (docValue != null) {
            return docValue.toString().trim();
        }
        return page.locator("[data-fieldname='" + fieldname + "'] input").last().inputValue().trim();
    }
}