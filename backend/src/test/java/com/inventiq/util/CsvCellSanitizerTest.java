package com.inventiq.util;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import org.junit.jupiter.api.Test;

class CsvCellSanitizerTest {

    @Test
    void prefixesSpreadsheetFormulaCellsButPreservesOrdinaryValues() {
        assertEquals("'=1+1", CsvCellSanitizer.protectFormula("=1+1"));
        assertEquals("'  +SUM(A1:A2)", CsvCellSanitizer.protectFormula("  +SUM(A1:A2)"));
        assertEquals("Inventory item", CsvCellSanitizer.protectFormula("Inventory item"));
        assertNull(CsvCellSanitizer.protectFormula(null));
    }
}
