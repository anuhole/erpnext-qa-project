package com.erpnext.utils;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Reads classpath JSON test data from testdata/. */
public final class JsonDataReader {
    private static final Logger LOG = LoggerFactory.getLogger(JsonDataReader.class);
    private static final ObjectMapper MAPPER = new ObjectMapper();

    private JsonDataReader() {}

    public static JsonNode readJson(String fileName) {
        String resourcePath = "testdata/" + fileName;
        try (InputStream input = JsonDataReader.class.getClassLoader().getResourceAsStream(resourcePath)) {
            if (input == null) {
                throw new IllegalArgumentException("JSON test data file not found: " + resourcePath);
            }
            return MAPPER.readTree(input);
        } catch (IOException e) {
            throw new IllegalStateException("Failed to read JSON file: " + resourcePath, e);
        }
    }

    public static Map<String, String> getTestData(String fileName, String key) {
        JsonNode node = readJson(fileName).path(key);
        if (node.isMissingNode() || node.isNull() || !node.isObject()) {
            throw new IllegalArgumentException("Expected JSON object at key '" + key + "' in " + fileName);
        }
        Map<String, String> data = new LinkedHashMap<>();
        node.fields().forEachRemaining(entry -> data.put(entry.getKey(), entry.getValue().asText()));
        return data;
    }

    public static Object[][] getArrayDataProvider(String fileName, String arrayKey) {
        JsonNode arrayNode = readJson(fileName).path(arrayKey);
        if (!arrayNode.isArray()) {
            throw new IllegalArgumentException("Expected JSON array at key '" + arrayKey + "' in " + fileName);
        }
        List<Map<String, String>> rows = new ArrayList<>();
        for (JsonNode item : arrayNode) {
            if (!item.isObject()) {
                throw new IllegalArgumentException("Expected JSON objects in array '" + arrayKey + "' in " + fileName);
            }
            Map<String, String> row = new LinkedHashMap<>();
            item.fields().forEachRemaining(entry -> row.put(entry.getKey(), entry.getValue().asText()));
            rows.add(row);
        }
        LOG.info("Loaded {} data-driven rows from {} [{}]", rows.size(), fileName, arrayKey);
        Object[][] result = new Object[rows.size()][1];
        for (int i = 0; i < rows.size(); i++) {
            result[i][0] = rows.get(i);
        }
        return result;
    }
}
