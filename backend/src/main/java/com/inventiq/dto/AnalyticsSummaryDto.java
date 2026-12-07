package com.inventiq.dto;

import java.math.BigDecimal;
import java.util.List;

public record AnalyticsSummaryDto(
        int totalProducts,
        long totalStockUnits,
        BigDecimal totalInventoryValue,
        int inStockCount,
        int lowStockCount,
        int excessStockCount,
        int outOfStockCount,
        Integer stockLevelPct,
        int optimizationScore,
        Double avgConfidence,
        Integer demandForecastPct,
        List<CategoryDistributionDto> categoryDistribution,
        List<MonthlyTrendDto> monthlyTrends,
        List<ProductPerformanceDto> productPerformance
) {
    public record CategoryDistributionDto(
            String category,
            long totalStock,
            int productCount,
            BigDecimal totalValue
    ) {}

    public record MonthlyTrendDto(
            String month,
            Long actual,
            Long predicted
    ) {}

    public record ProductPerformanceDto(
            String productId,
            String name,
            String sku,
            String category,
            int currentStock,
            int minStock,
            String status,
            Integer trendValue,
            String trendLabel,
            Integer probabilityScore,
            Integer percentFromAvg
    ) {}
}
