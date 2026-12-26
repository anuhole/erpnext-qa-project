package com.erpnext.pages;

import com.erpnext.config.ConfigReader;
import com.erpnext.utils.WaitUtils;
import com.microsoft.playwright.Locator;
import com.microsoft.playwright.Page;
import com.microsoft.playwright.options.WaitUntilState;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Page Object for ERPNext login. */
public class LoginPage {
    private static final Logger LOG = LoggerFactory.getLogger(LoginPage.class);
    private static final String DESK_VISIBLE_SELECTOR =
            ".desk-page:visible, .navbar-home:visible, .desktop-wrapper:visible, #desk-dock:visible";
    private static final String LOGIN_OR_DESK_VISIBLE_SELECTOR =
            "#login_email:visible, " + DESK_VISIBLE_SELECTOR;
    private final Page page;
    private final Locator emailInput;
    private final Locator passwordInput;
    private final Locator loginButton;

    public LoginPage(Page page) {
        this.page = page;
        this.emailInput = page.locator("#login_email");
        this.passwordInput = page.locator("#login_password");
        this.loginButton = page.locator("button:has-text('Continue'), button.btn-login").first();
    }

    /** Waits until either the login input or a visible Desk shell element is rendered. */
    public void waitForLoginOrDesk() {
        page.locator(LOGIN_OR_DESK_VISIBLE_SELECTOR).first().waitFor(new Locator.WaitForOptions().setTimeout(60000));
    }

    public void login(String username, String password) {
        LOG.info("Logging in to ERPNext as '{}'", username);
        page.navigate(ConfigReader.getBaseUrl() + "/login",
                new Page.NavigateOptions().setWaitUntil(WaitUntilState.DOMCONTENTLOADED).setTimeout(60000));
        WaitUtils.waitForNetworkIdle(page);
        waitForLoginOrDesk();
        if (isLoggedIn() || !emailInput.isVisible()) {
            LOG.info("Already authenticated at {}", page.url());
            return;
        }
        emailInput.fill(username);
        passwordInput.fill(password);
        loginButton.click();
        WaitUtils.waitForNetworkIdle(page);
        page.locator(DESK_VISIBLE_SELECTOR).first().waitFor(new Locator.WaitForOptions().setTimeout(60000));
        WaitUtils.waitForNetworkIdle(page);
    }

    public void logout() {
        page.locator(".dropdown-navbar-user").click();
        page.locator("button:has-text('Log out')").click();
        WaitUtils.waitForNetworkIdle(page);
    }

    public boolean isLoggedIn() {
        return !page.url().contains("/login")
                && page.locator(DESK_VISIBLE_SELECTOR).count() > 0;
    }
}
