package com.inventiq.util;

public final class CsvCellSanitizer {

    private CsvCellSanitizer() {}

    public static String protectFormula(String value) {
        if (value == null || value.isEmpty()) {
            return value;
        }

        int firstNonWhitespace = 0;
        while (firstNonWhitespace < value.length()
                && Character.isWhitespace(value.charAt(firstNonWhitespace))) {
            firstNonWhitespace++;
        }

        if (firstNonWhitespace < value.length()
                && "=+-@".indexOf(value.charAt(firstNonWhitespace)) >= 0) {
            return "'" + value;
        }
        return value;
    }
}
