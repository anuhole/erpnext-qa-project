package com.erpnext.factory;

import com.erpnext.config.ConfigReader;
import com.microsoft.playwright.*;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;

/** Thread-local Playwright lifecycle management for parallel TestNG methods. */
public final class PlaywrightFactory {
    private static final Logger LOG = LoggerFactory.getLogger(PlaywrightFactory.class);
    private static final Object STORAGE_STATE_LOCK = new Object();
    private static final ThreadLocal<Playwright> PLAYWRIGHT = new ThreadLocal<>();
    private static final ThreadLocal<Browser> BROWSER = new ThreadLocal<>();
    private static final ThreadLocal<BrowserContext> CONTEXT = new ThreadLocal<>();
    private static final ThreadLocal<Page> PAGE = new ThreadLocal<>();

    private PlaywrightFactory() {}

    public static Page initBrowser(boolean useStorageState) {
        String browserName = ConfigReader.getBrowser().toLowerCase();
        Playwright playwright = Playwright.create();
        PLAYWRIGHT.set(playwright);
        BrowserType.LaunchOptions launchOptions = new BrowserType.LaunchOptions().setHeadless(ConfigReader.isHeadless());
        Browser browser;
        switch (browserName) {
            case "firefox": browser = playwright.firefox().launch(launchOptions); break;
            case "webkit": browser = playwright.webkit().launch(launchOptions); break;
            case "chromium": browser = playwright.chromium().launch(launchOptions); break;
            default: throw new IllegalArgumentException("Unsupported browser: " + browserName);
        }
        BROWSER.set(browser);
        Browser.NewContextOptions options = new Browser.NewContextOptions().setViewportSize(1920, 1080);
        Path storagePath = Paths.get(ConfigReader.getAuthStatePath());
        BrowserContext context;
        synchronized (STORAGE_STATE_LOCK) {
            if (useStorageState && Files.exists(storagePath)) options.setStorageStatePath(storagePath);
            context = browser.newContext(options);
        }
        context.setDefaultTimeout(ConfigReader.getTimeout());
        context.tracing().start(new Tracing.StartOptions().setScreenshots(true).setSnapshots(true).setSources(true));
        CONTEXT.set(context);
        Page page = context.newPage();
        page.setDefaultTimeout(ConfigReader.getTimeout());
        PAGE.set(page);
        LOG.info("Initialized Playwright browser='{}', headless={}", browserName, ConfigReader.isHeadless());
        return page;
    }

    public static void saveStorageState() {
        BrowserContext context = CONTEXT.get();
        if (context != null) {
            Path path = Paths.get(ConfigReader.getAuthStatePath());
            synchronized (STORAGE_STATE_LOCK) {
                context.storageState(new BrowserContext.StorageStateOptions().setPath(path));
            }
            LOG.info("Saved storageState to {}", path.toAbsolutePath());
        }
    }

    public static Page getPage() { return PAGE.get(); }
    public static BrowserContext getContext() { return CONTEXT.get(); }

    public static void closeAll() {
        try {
            if (PAGE.get() != null) PAGE.get().close();
            if (CONTEXT.get() != null) CONTEXT.get().close();
            if (BROWSER.get() != null) BROWSER.get().close();
            if (PLAYWRIGHT.get() != null) PLAYWRIGHT.get().close();
        } catch (Exception e) {
            LOG.warn("Error closing Playwright resources", e);
        } finally {
            PAGE.remove();
            CONTEXT.remove();
            BROWSER.remove();
            PLAYWRIGHT.remove();
        }
    }
}
