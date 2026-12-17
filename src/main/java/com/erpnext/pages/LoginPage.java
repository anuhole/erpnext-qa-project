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
        emailInput = page.locator("#login_email");
        passwordInput = page.locator("#login_password");
        loginButton = page.locator("button.btn-login");
    }

    public void login(String username, String password) {
        LOG.info("Logging in to ERPNext as '{}'", username);
        page.navigate(ConfigReader.getBaseUrl() + "/login");
        emailInput.fill(username);
        passwordInput.fill(password);
        loginButton.click();
        WaitUtils.waitForNetworkIdle(page);
        page.locator(".desk-page, .navbar-home").first().waitFor();
    }

    public void logout() {
        page.locator(".dropdown-navbar-user").click();
        page.locator("button:has-text('Log out')").click();
        WaitUtils.waitForNetworkIdle(page);
    }

    public boolean isLoggedIn() { return page.locator(".navbar-home").count() > 0 && !page.url().contains("/login"); }
}
