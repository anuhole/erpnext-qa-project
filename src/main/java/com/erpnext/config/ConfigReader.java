package com.erpnext.config;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.io.InputStream;
import java.util.Properties;

/** Loads test configuration and allows JVM properties to override it. */
public final class ConfigReader {
    private static final Logger LOG = LoggerFactory.getLogger(ConfigReader.class);
    private static final Properties PROPERTIES = new Properties();
    private static boolean loaded;

    private ConfigReader() {}

    public static synchronized void load() {
        if (loaded) return;
        try (InputStream input = ConfigReader.class.getClassLoader().getResourceAsStream("config.properties")) {
            if (input == null) throw new IllegalStateException("config.properties not found on classpath.");
            PROPERTIES.load(input);
            loaded = true;
            LOG.info("Loaded configuration from config.properties");
        } catch (IOException e) {
            throw new IllegalStateException("Failed to load config.properties", e);
        }
    }

    public static String get(String key) {
        if (!loaded) load();
        String systemValue = System.getProperty(key);
        return systemValue != null && !systemValue.isBlank() ? systemValue : PROPERTIES.getProperty(key);
    }

    public static String getBaseUrl() { return get("baseUrl"); }
    public static String getUsername() { return get("username"); }
    public static String getPassword() { return get("password"); }
    public static String getBrowser() { return get("browser"); }
    public static boolean isHeadless() { return Boolean.parseBoolean(get("headless")); }
    public static double getTimeout() {
        String value = get("timeout");
        return value == null ? 30000.0 : Double.parseDouble(value);
    }
    public static String getAuthStatePath() {
        String value = get("authStatePath");
        return value == null || value.isBlank() ? "auth-state.json" : value;
    }

    public static String getApiKey() {
        return getWithEnvFallback("apiKey", "ERPNEXT_API_KEY");
    }

    public static String getApiSecret() {
        return getWithEnvFallback("apiSecret", "ERPNEXT_API_SECRET");
    }

    private static String getWithEnvFallback(String key, String envVar) {
        if (!loaded) load();
        String systemValue = System.getProperty(key);
        if (systemValue != null && !systemValue.isBlank()) return systemValue;
        String envValue = System.getenv(envVar);
        if (envValue != null && !envValue.isBlank()) return envValue;
        return PROPERTIES.getProperty(key);
    }
}
