package com.erpnext.pages.accounting;

import com.erpnext.config.ConfigReader;
import com.erpnext.utils.WaitUtils;
import com.microsoft.playwright.Locator;
import com.microsoft.playwright.Page;
import com.microsoft.playwright.options.WaitForSelectorState;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;

/** Page Object for the ERPNext Chart of Accounts tree view (/desk/account/view/tree). */
public class ChartOfAccountsPage {
    private static final Logger LOG = LoggerFactory.getLogger(ChartOfAccountsPage.class);
    private final Page page;

    public ChartOfAccountsPage(Page page) {
        this.page = page;
    }

    public void open(String company) {
        String baseUrl = getBaseUrl();
        String url = baseUrl + "/desk/account/view/tree";
        if (company != null && !company.isBlank()) {
            url += "?company=" + encode(company);
        }
        LOG.info("Opening Chart of Accounts: {}", url);
        page.navigate(url);
        WaitUtils.waitForNetworkIdle(page);
        WaitUtils.waitForFreezeToDisappear(page);
        WaitUtils.waitForAjax(page);
        page.locator(".tree-node, .tree-children, .tree-link").first()
                .waitFor(new Locator.WaitForOptions().setTimeout(15000));
        if (company != null && !company.isBlank()) {
            ensureCompanyFilter(company);
        }
    }

    private void ensureCompanyFilter(String company) {
        try {
            Locator companyInput = page.locator("[data-fieldname='company'] input:visible").first();
            if (companyInput.count() > 0 && !company.equalsIgnoreCase(companyInput.inputValue().trim())) {
                companyInput.click();
                companyInput.fill(company);
                companyInput.press("Enter");
                WaitUtils.waitForNetworkIdle(page);
                WaitUtils.waitForFreezeToDisappear(page);
                WaitUtils.waitForAjax(page);
            }
        } catch (Exception e) {
            LOG.debug("Company filter adjustment skipped: {}", e.getMessage());
        }
    }

    public void createChildAccount(String company, String parentAccountName, String newAccountName,
                                   boolean isGroup, String accountType) {
        open(company);
        Locator dialog = openAddChildDialog(parentAccountName);
        WaitUtils.waitForAjax(page);

        Locator groupCheckbox = dialog.locator("[data-fieldname='is_group'] input[type='checkbox']").first();
        if (groupCheckbox.count() > 0 && groupCheckbox.isChecked() != isGroup) {
            groupCheckbox.click();
        }

        if (accountType != null && !accountType.isBlank()) {
            Locator typeSelect = dialog.locator("[data-fieldname='account_type'] select").first();
            typeSelect.waitFor();
            typeSelect.selectOption(accountType);
            WaitUtils.waitForAjax(page);
        }

        // Fill account_name last and verify it stuck so dialog init or field change handlers do not wipe it.
        Locator nameInput = dialog.locator("[data-fieldname='account_name'] input").first();
        nameInput.waitFor();
        nameInput.click();
        nameInput.fill(newAccountName);
        nameInput.dispatchEvent("input");
        nameInput.dispatchEvent("change");
        nameInput.blur();
        if (!newAccountName.equals(nameInput.inputValue().trim())) {
            nameInput.click();
            nameInput.fill(newAccountName);
            nameInput.dispatchEvent("input");
            nameInput.dispatchEvent("change");
        }

        clickCreateNewButton(dialog);
        dialog.waitFor(new Locator.WaitForOptions()
                .setState(WaitForSelectorState.HIDDEN)
                .setTimeout(15000));
        WaitUtils.waitForFreezeToDisappear(page);
        WaitUtils.waitForNetworkIdle(page);
        WaitUtils.waitForAjax(page);
    }

    public void attemptCreateChildAccountWithoutName(String company, String parentAccountName) {
        open(company);
        Locator dialog = openAddChildDialog(parentAccountName);
        WaitUtils.waitForAjax(page);

        Locator nameInput = dialog.locator("[data-fieldname='account_name'] input").first();
        nameInput.waitFor();
        nameInput.fill("");
        nameInput.dispatchEvent("change");

        clickCreateNewButton(dialog);
        WaitUtils.waitForFreezeToDisappear(page);
        WaitUtils.waitForAjax(page);
        page.waitForTimeout(500);
    }

    private void clickCreateNewButton(Locator dialog) {
        // Frappe v16 modal uses a black primary button labeled "Create New" without Bootstrap's .btn-primary class.
        Locator createBtn = dialog.locator(
                "button:has-text('Create New'):visible, .modal-footer button:has-text('Create'):visible, .modal-footer .btn-primary:visible")
                .first();
        createBtn.waitFor(new Locator.WaitForOptions().setTimeout(10000));
        createBtn.click();
    }

    public boolean isAccountVisibleUnderParent(String company, String parentAccountName, String childAccountName) {
        open(company);
        Locator parentNode = expandAndFindNode(parentAccountName);
        if (parentNode == null) {
            LOG.warn("Parent account node '{}' not found in Chart of Accounts.", parentAccountName);
            return false;
        }
        expandNodeIfCollapsed(parentNode);
        WaitUtils.waitForAjax(page);
        Locator childLink = parentNode.locator(".tree-children .tree-link")
                .filter(new Locator.FilterOptions().setHasText(childAccountName))
                .first();
        try {
            childLink.waitFor(new Locator.WaitForOptions().setTimeout(10000));
            return childLink.isVisible();
        } catch (Exception e) {
            return false;
        }
    }

    public String getValidationErrorText() {
        // 1. Separate msgprint / alert modal stacked on top of the Add Child modal.
        Locator msgprints = page.locator(".modal-dialog .msgprint:visible");
        if (msgprints.count() > 0) {
            return msgprints.last().innerText().trim();
        }

        // 2. Visible toast / desk alert.
        Locator toast = page.locator(".es-toast .es-toast__message:visible, .desk-alert:visible").last();
        if (toast.count() > 0 && toast.isVisible()) {
            String toastText = toast.innerText().trim();
            if (!toastText.isBlank()) {
                return toastText;
            }
        }

        // 3. Inline mandatory validation inside the still-open Add Child dialog.
        Locator openDialog = page.locator(".modal-dialog:visible").last();
        if (openDialog.count() > 0 && openDialog.isVisible()) {
            Locator hasError = openDialog.locator(".has-error, .frappe-control.has-error, .reqd.has-error").first();
            if (hasError.count() > 0) {
                String label = hasError.innerText().trim();
                return label.isBlank() ? "Mandatory field validation error" : "Missing required field: " + label;
            }
            Locator nameInput = openDialog.locator("[data-fieldname='account_name'] input").first();
            if (nameInput.count() > 0 && nameInput.inputValue().trim().isBlank()) {
                Object requiredAttr = nameInput.evaluate("el => el.required || el.getAttribute('aria-invalid') === 'true'");
                boolean dialogStillOpen = openDialog.isVisible();
                if (Boolean.TRUE.equals(requiredAttr) || dialogStillOpen) {
                    return "Account Name is required (save blocked in Add Child dialog)";
                }
            }
        }
        return "";
    }

    private Locator openAddChildDialog(String parentAccountName) {
        Locator parentNode = expandAndFindNode(parentAccountName);
        if (parentNode == null) {
            throw new IllegalStateException("Parent account node not found in Chart of Accounts: " + parentAccountName);
        }
        Locator parentLink = parentNode.locator(":scope > .tree-link").first();
        parentLink.scrollIntoViewIfNeeded();
        parentLink.click();
        WaitUtils.waitForAjax(page);

        clickAddChildAction(parentNode);

        Locator dialog = page.locator(".modal-dialog:visible").last();
        dialog.waitFor(new Locator.WaitForOptions().setTimeout(10000));
        dialog.locator("[data-fieldname='account_name'] input").first().waitFor();
        return dialog;
    }

    private void clickAddChildAction(Locator parentNode) {
        // Frappe v14/v15 displays an inline "Add Child" button directly in the node toolbar.
        Locator directAddChild = parentNode.locator(
                ":scope > .tree-node-toolbar button:has-text('Add Child'):visible, "
                        + ":scope > .tree-link button:has-text('Add Child'):visible").first();
        if (directAddChild.count() > 0 && directAddChild.isVisible()) {
            directAddChild.click();
            return;
        }
        Locator pageAddChild = page.locator(
                ".tree-node-toolbar:visible button:has-text('Add Child'), button:has-text('Add Child'):visible").first();
        if (pageAddChild.count() > 0 && pageAddChild.isVisible()) {
            pageAddChild.click();
            return;
        }

        // Frappe v16 places "Add Child" inside the selected row's overflow ("...") menu button.
        Object openedMenu = parentNode.evaluate(
                "node => {"
                        + " const isVisible = el => Boolean(el && el.offsetParent !== null);"
                        + " const isOutsideChildren = el => {"
                        + "   const childTree = node.querySelector(':scope > .tree-children');"
                        + "   return !childTree || !childTree.contains(el);"
                        + " };"
                        + " const isLabelOrLink = el => el.classList.contains('tree-label') || el.classList.contains('tree-link');"
                        + " const rawCandidates = Array.from(node.querySelectorAll('button, [role=\"button\"], [aria-haspopup=\"menu\"], .menu-btn-group button, a.dropdown-toggle'))"
                        + "   .filter(el => isVisible(el) && isOutsideChildren(el) && !isLabelOrLink(el));"
                        + " const toolbarButtons = rawCandidates.filter(el => Boolean(el.closest('.tree-node-toolbar, [class*=\"toolbar\"], [class*=\"actions\"], .btn-group, .menu-btn-group')));"
                        + " const pool = toolbarButtons.length > 0 ? toolbarButtons : rawCandidates;"
                        + " if (pool.length === 0) return null;"
                        + " const describe = el => ((el.getAttribute('aria-label') || '') + ' ' + (el.getAttribute('title') || '') + ' ' + (el.getAttribute('data-original-title') || '') + ' ' + (typeof el.className === 'string' ? el.className : '')).toLowerCase();"
                        + " const menuBtn = pool.find(el => el.getAttribute('aria-haspopup') === 'menu')"
                        + "   || pool.find(el => { const d = describe(el); return d.includes('more') || d.includes('menu') || d.includes('action') || d.includes('option') || d.includes('ellipsis'); })"
                        + "   || pool[pool.length - 1];"
                        + " menuBtn.click();"
                        + " return describe(menuBtn) || menuBtn.tagName;"
                        + "}");
        LOG.info("Opened TreeView node overflow menu via: {}", openedMenu);
        if (openedMenu == null) {
            throw new IllegalStateException("Could not find 'Add Child' button or overflow menu on selected Chart of Accounts node.");
        }

        Locator addChildMenuItem = page.locator(
                "[role='menu']:visible [role='menuitem']:visible, "
                        + ".es-menu [role='menuitem']:visible, "
                        + ".dropdown-menu:visible a:visible, "
                        + ".dropdown-menu:visible button:visible, "
                        + ".dropdown-menu:visible .dropdown-item:visible, "
                        + ".dropdown-menu:visible li:visible, "
                        + "[role='menuitem']:visible")
                .filter(new Locator.FilterOptions().setHasText("Add Child"))
                .first();
        addChildMenuItem.waitFor(new Locator.WaitForOptions().setTimeout(10000));
        addChildMenuItem.click();
    }

    private Locator expandAndFindNode(String targetAccountName) {
        String baseName = stripCompanySuffix(targetAccountName);
        // Try expanding ancestors incrementally (e.g., Root -> Expenses -> Indirect Expenses).
        for (int pass = 0; pass < 15; pass++) {
            Locator exactMatch = findTreeNode(targetAccountName);
            if (exactMatch != null && exactMatch.locator(":scope > .tree-link").first().isVisible()) {
                return exactMatch;
            }
            if (!baseName.equals(targetAccountName)) {
                Locator baseMatch = findTreeNode(baseName);
                if (baseMatch != null && baseMatch.locator(":scope > .tree-link").first().isVisible()) {
                    return baseMatch;
                }
            }

            boolean expandedAny = expandRelevantNodes(baseName);
            if (!expandedAny) {
                break;
            }
            WaitUtils.waitForAjax(page);
            page.waitForTimeout(400);
        }
        Locator fallback = findTreeNode(targetAccountName);
        return fallback != null ? fallback : findTreeNode(baseName);
    }

    private Locator findTreeNode(String accountText) {
        // Match visible .tree-link elements by text or decoded data-label (Frappe v16 strips " - <abbr>" from display text).
        String baseName = stripCompanySuffix(accountText);
        Locator byVisibleText = findMatchingVisibleLink(accountText);
        if (byVisibleText != null) {
            return byVisibleText.locator("xpath=..");
        }
        if (!baseName.equalsIgnoreCase(accountText)) {
            Locator byBaseText = findMatchingVisibleLink(baseName);
            if (byBaseText != null) {
                return byBaseText.locator("xpath=..");
            }
        }
        Locator anyLinks = page.locator(".tree-link")
                .filter(new Locator.FilterOptions().setHasText(baseName));
        if (anyLinks.count() > 0) {
            return pickBestMatchingLink(anyLinks, baseName).locator("xpath=..");
        }
        return null;
    }

    private Locator findMatchingVisibleLink(String targetText) {
        Locator byText = page.locator(".tree-link:visible")
                .filter(new Locator.FilterOptions().setHasText(targetText));
        if (byText.count() > 0) {
            return pickBestMatchingLink(byText, targetText);
        }
        // Check data-label attribute (URL-encoded full account name like "Indirect%20Expenses%20-%20C").
        String lowerTarget = targetText.toLowerCase().trim();
        Locator allVisible = page.locator(".tree-link:visible");
        int count = allVisible.count();
        for (int i = 0; i < count; i++) {
            Locator candidate = allVisible.nth(i);
            String dataLabel = candidate.getAttribute("data-label");
            if (dataLabel != null && !dataLabel.isBlank()) {
                String decoded = java.net.URLDecoder.decode(dataLabel, StandardCharsets.UTF_8).toLowerCase().trim();
                if (decoded.equals(lowerTarget) || decoded.startsWith(lowerTarget + " - ")) {
                    return candidate;
                }
            }
        }
        return null;
    }

    private Locator pickBestMatchingLink(Locator links, String accountText) {
        String lowerTarget = accountText.toLowerCase().trim();
        int count = links.count();
        Locator best = links.first();
        int bestLen = Integer.MAX_VALUE;
        for (int i = 0; i < count; i++) {
            Locator candidate = links.nth(i);
            String text = candidate.innerText().trim();
            String lowerText = text.toLowerCase();
            if (lowerText.equals(lowerTarget)) {
                return candidate;
            }
            if (lowerText.contains(lowerTarget) && text.length() < bestLen) {
                best = candidate;
                bestLen = text.length();
            }
        }
        return best;
    }

    private boolean expandRelevantNodes(String targetBaseName) {
        Object clicked = page.evaluate(
                "target => {"
                        + " const lower = target.toLowerCase();"
                        + " let preferredRoots = [];"
                        + " if (lower.includes('expense')) preferredRoots = ['expenses'];"
                        + " else if (lower.includes('income') || lower.includes('sales')) preferredRoots = ['income'];"
                        + " else if (lower.includes('asset') || lower.includes('debtor') || lower.includes('cash') || lower.includes('bank')) preferredRoots = ['application of funds', 'assets'];"
                        + " else if (lower.includes('liabilit') || lower.includes('tax') || lower.includes('creditor') || lower.includes('payable')) preferredRoots = ['source of funds', 'liabilities', 'duties and taxes'];"
                        + " else if (lower.includes('equity') || lower.includes('capital')) preferredRoots = ['source of funds', 'equity', 'capital'];"
                        + " const decodeLabel = link => {"
                        + "   const raw = link.getAttribute('data-label') || '';"
                        + "   try { return decodeURIComponent(raw).toLowerCase(); } catch (e) { return raw.toLowerCase(); }"
                        + " };"
                        + " const nodes = Array.from(document.querySelectorAll('.tree-node'));"
                        + " const isAlreadyOpen = node => {"
                        + "   if (node.classList.contains('opened')) return true;"
                        + "   const children = node.querySelector(':scope > .tree-children');"
                        + "   return Boolean(children && children.offsetParent !== null && children.children.length > 0);"
                        + " };"
                        + " const isVisibleGroup = node => {"
                        + "   if (node.getAttribute('data-is-group') === '0') return false;"
                        + "   const link = node.querySelector(':scope > .tree-link');"
                        + "   return Boolean(link && link.offsetParent !== null);"
                        + " };"
                        + " const clickExpand = node => {"
                        + "   const link = node.querySelector(':scope > .tree-link');"
                        + "   if (!link) return false;"
                        + "   link.scrollIntoView({ block: 'center' });"
                        + "   link.click();"
                        + "   return true;"
                        + " };"
                        + " for (const node of nodes) {"
                        + "   if (isAlreadyOpen(node) || !isVisibleGroup(node)) continue;"
                        + "   const link = node.querySelector(':scope > .tree-link');"
                        + "   const text = (link.innerText || '').trim().toLowerCase();"
                        + "   const label = decodeLabel(link);"
                        + "   if (text === lower || label === lower || label.startsWith(lower + ' - ') || text.includes(lower)) {"
                        + "     return clickExpand(node);"
                        + "   }"
                        + " }"
                        + " for (const keyword of preferredRoots) {"
                        + "   for (const node of nodes) {"
                        + "     if (isAlreadyOpen(node) || !isVisibleGroup(node)) continue;"
                        + "     const link = node.querySelector(':scope > .tree-link');"
                        + "     const text = (link.innerText || '').trim().toLowerCase();"
                        + "     const label = decodeLabel(link);"
                        + "     if (text === keyword || label === keyword || label.startsWith(keyword + ' - ') || text.startsWith(keyword)) {"
                        + "       return clickExpand(node);"
                        + "     }"
                        + "   }"
                        + " }"
                        + " const fallbackKeywords = ['root', 'expenses', 'income', 'assets', 'liabilities', 'equity'];"
                        + " for (const node of nodes) {"
                        + "   if (isAlreadyOpen(node) || !isVisibleGroup(node)) continue;"
                        + "   const link = node.querySelector(':scope > .tree-link');"
                        + "   const text = (link.innerText || '').trim().toLowerCase();"
                        + "   if (fallbackKeywords.some(k => text === k || text.includes(k))) {"
                        + "     return clickExpand(node);"
                        + "   }"
                        + " }"
                        + " return false;"
                        + "}",
                targetBaseName);
        return Boolean.TRUE.equals(clicked);
    }

    private void expandNodeIfCollapsed(Locator treeNode) {
        Object isOpened = treeNode.evaluate(
                "el => el.classList.contains('opened')"
                        + " || (() => { const c = el.querySelector(':scope > .tree-children'); return Boolean(c && c.offsetParent !== null && c.children.length > 0); })()");
        if (!Boolean.TRUE.equals(isOpened)) {
            treeNode.locator(":scope > .tree-link").first().click();
            WaitUtils.waitForAjax(page);
        }
    }

    private String stripCompanySuffix(String accountName) {
        int idx = accountName.lastIndexOf(" - ");
        return idx > 0 ? accountName.substring(0, idx).trim() : accountName.trim();
    }

    private String getBaseUrl() {
        String baseUrl = ConfigReader.getBaseUrl();
        return baseUrl.endsWith("/") ? baseUrl.substring(0, baseUrl.length() - 1) : baseUrl;
    }

    private String encode(String value) {
        return URLEncoder.encode(value, StandardCharsets.UTF_8).replace("+", "%20");
    }
}
