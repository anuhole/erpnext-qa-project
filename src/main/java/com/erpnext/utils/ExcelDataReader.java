package com.erpnext.utils;

import org.apache.poi.ss.usermodel.*;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.io.InputStream;
import java.util.*;

/** Reads classpath Excel test data from testdata/. */
public final class ExcelDataReader {
    private static final Logger LOG = LoggerFactory.getLogger(ExcelDataReader.class);
    private static final DataFormatter FORMATTER = new DataFormatter();
    private ExcelDataReader() {}

    public static List<Map<String, String>> readSheet(String fileName, String sheetName) {
        String resourcePath = "testdata/" + fileName;
        List<Map<String, String>> rows = new ArrayList<>();
        try (InputStream input = ExcelDataReader.class.getClassLoader().getResourceAsStream(resourcePath)) {
            if (input == null) throw new IllegalArgumentException("Test data file not found: " + resourcePath);
            try (Workbook workbook = new XSSFWorkbook(input)) {
                Sheet sheet = workbook.getSheet(sheetName);
                if (sheet == null) throw new IllegalArgumentException("Sheet '" + sheetName + "' not found in " + resourcePath);
                Row headerRow = sheet.getRow(0);
                if (headerRow == null) return rows;
                List<String> headers = new ArrayList<>();
                for (int c = 0; c < headerRow.getLastCellNum(); c++) {
                    headers.add(FORMATTER.formatCellValue(headerRow.getCell(c)).trim());
                }
                for (int r = 1; r <= sheet.getLastRowNum(); r++) {
                    Row row = sheet.getRow(r);
                    if (row == null) continue;
                    Map<String, String> rowMap = new LinkedHashMap<>();
                    for (int c = 0; c < headers.size(); c++) {
                        Cell cell = row.getCell(c);
                        rowMap.put(headers.get(c), cell == null ? "" : FORMATTER.formatCellValue(cell).trim());
                    }
                    rows.add(rowMap);
                }
            }
            LOG.info("Read {} rows from {} [{}]", rows.size(), resourcePath, sheetName);
        } catch (IOException e) {
            throw new IllegalStateException("Failed to read Excel file: " + resourcePath, e);
        }
        return rows;
    }

    public static Object[][] getDataProvider(String fileName, String sheetName) {
        List<Map<String, String>> data = readSheet(fileName, sheetName);
        Object[][] result = new Object[data.size()][1];
        for (int i = 0; i < data.size(); i++) result[i][0] = data.get(i);
        return result;
    }
}
