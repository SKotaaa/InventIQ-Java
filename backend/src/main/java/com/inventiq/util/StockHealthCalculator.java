package com.inventiq.util;

/**
 * Single Source of Truth for stock health calculations matching frontend rules.
 */
public final class StockHealthCalculator {

    private StockHealthCalculator() {}

    public static int resolveSafeMinStock(Integer minStock, int currentStock) {
        if (minStock != null && minStock > 0) {
            return minStock;
        }
        return Math.max(100, (int) Math.round(currentStock * 0.5));
    }

    public static String getHealthStatus(Integer currentStock, Integer minStock) {
        int s = Math.max(0, currentStock == null ? 0 : currentStock);
        int m = resolveSafeMinStock(minStock, s);
        if (s == 0) {
            return "No Stock";
        }
        if (s < m) {
            return "Low Stock";
        }
        if (s <= m * 1.5) {
            return "In Stock";
        }
        return "Excess Stock";
    }

    public static String determineTrend(int prediction, int currentStock, String existingTrend) {
        int diff = prediction - currentStock;
        if (Math.abs(diff) <= 5 && currentStock > 0) {
            return "Target Reached";
        }
        if (diff > 10) {
            return "High";
        }
        if (diff < -10) {
            return "Declining";
        }
        return (existingTrend != null && !existingTrend.isBlank()) ? existingTrend : "Stable";
    }

    public static int resolveCurrentStock(Integer rawStock) {
        return rawStock == null ? 0 : Math.max(0, rawStock);
    }
}
