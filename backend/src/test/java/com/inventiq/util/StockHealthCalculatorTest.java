package com.inventiq.util;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class StockHealthCalculatorTest {

    @Test
    void resolveSafeMinStockUsesFallbackWhenZeroOrNull() {
        assertEquals(100, StockHealthCalculator.resolveSafeMinStock(0, 50));
        assertEquals(500, StockHealthCalculator.resolveSafeMinStock(null, 1000));
        assertEquals(75, StockHealthCalculator.resolveSafeMinStock(75, 500));
    }

    @Test
    void getHealthStatusMatchesSingleSourceOfTruthRules() {
        assertEquals("No Stock", StockHealthCalculator.getHealthStatus(0, 50));
        assertEquals("Low Stock", StockHealthCalculator.getHealthStatus(40, 50));
        assertEquals("In Stock", StockHealthCalculator.getHealthStatus(50, 50));
        assertEquals("In Stock", StockHealthCalculator.getHealthStatus(75, 50));
        assertEquals("Excess Stock", StockHealthCalculator.getHealthStatus(76, 50));
    }

    @Test
    void resolveCurrentStockUsesPersistedStockAndPreservesZero() {
        assertEquals(0, StockHealthCalculator.resolveCurrentStock(0));
        assertEquals(250, StockHealthCalculator.resolveCurrentStock(250));
        assertEquals(0, StockHealthCalculator.resolveCurrentStock(null));
        assertEquals(0, StockHealthCalculator.resolveCurrentStock(-1));
    }
}
