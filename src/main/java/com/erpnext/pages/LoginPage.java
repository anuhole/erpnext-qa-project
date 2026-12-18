package com.erpnext.pages;

import com.erpnext.config.ConfigReader;
import com.erpnext.utils.WaitUtils;
import com.microsoft.playwright.Locator;
import com.microsoft.playwright.Page;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Page Object for ERPNext login. */
public class LoginPage {
    private static final Logger LOG = LoggerFactory.getLogger(LoginPage.class);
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

    public void login(String username, String password) {
        LOG.info("Logging in to ERPNext as '{}'", username);
        page.navigate(ConfigReader.getBaseUrl() + "/login");
        WaitUtils.waitForNetworkIdle(page);
        page.locator("#login_email, .navbar-home, .desktop-wrapper, #desk-dock").first().waitFor();
        if (isLoggedIn() || !emailInput.isVisible()) {
            LOG.info("Already authenticated at {}", page.url());
            return;
        }
        emailInput.fill(username);
        passwordInput.fill(password);
        loginButton.click();
        WaitUtils.waitForNetworkIdle(page);
        page.locator(".desk-page, .navbar-home, .desktop-wrapper, #desk-dock").first().waitFor();
        WaitUtils.waitForNetworkIdle(page);
    }

    public void logout() {
        page.locator(".dropdown-navbar-user").click();
        page.locator("button:has-text('Log out')").click();
        WaitUtils.waitForNetworkIdle(page);
    }

    public boolean isLoggedIn() {
        return !page.url().contains("/login")
                && page.locator(".navbar-home, .desktop-wrapper, #desk-dock").count() > 0;
    }
}
