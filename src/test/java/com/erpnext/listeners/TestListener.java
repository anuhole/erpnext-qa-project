package com.erpnext.listeners;

import com.erpnext.factory.PlaywrightFactory;
import com.microsoft.playwright.BrowserContext;
import com.microsoft.playwright.Page;
import com.microsoft.playwright.Tracing;
import io.qameta.allure.Allure;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.testng.ITestListener;
import org.testng.ITestResult;

import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;

/** Captures screenshots and Playwright traces for failed tests. */
public class TestListener implements ITestListener {
    private static final Logger LOG = LoggerFactory.getLogger(TestListener.class);

    @Override
    public void onTestSuccess(ITestResult result) {
        BrowserContext context = PlaywrightFactory.getContext();
        if (context != null) {
            try {
                context.tracing().stop();
                LOG.debug("Discarded trace for passed test: {}", result.getName());
            } catch (Exception e) {
                LOG.debug("Could not stop trace on success: {}", e.getMessage());
            }
        }
    }

    @Override
    public void onTestFailure(ITestResult result) {
        String testName = result.getName();
        LOG.error("Test failed: {}", testName);
        Page page = PlaywrightFactory.getPage();
        if (page != null) {
            try {
                byte[] screenshot = page.screenshot(new Page.ScreenshotOptions().setFullPage(true));
                Files.createDirectories(Paths.get("screenshots"));
                Files.write(Paths.get("screenshots").resolve(testName + ".png"), screenshot);
                Allure.addAttachment("Failure Screenshot - " + testName, "image/png",
                        new ByteArrayInputStream(screenshot), ".png");
            } catch (Exception e) {
                LOG.warn("Failed to capture screenshot for {}", testName, e);
            }
        }
        BrowserContext context = PlaywrightFactory.getContext();
        if (context != null) {
            try {
                Path traceDir = Paths.get("traces");
                Files.createDirectories(traceDir);
                Path traceFile = traceDir.resolve(testName + ".zip");
                context.tracing().stop(new Tracing.StopOptions().setPath(traceFile));
                try (InputStream input = Files.newInputStream(traceFile)) {
                    Allure.addAttachment("Playwright Trace - " + testName, "application/zip", input, ".zip");
                }
            } catch (Exception e) {
                LOG.warn("Failed to save Playwright trace for {}", testName, e);
            }
        }
    }
}
