package com.inventiq.service;

import com.inventiq.dto.AnalyticsSummaryDto;
import com.inventiq.dto.AnalyticsSummaryDto.CategoryDistributionDto;
import com.inventiq.dto.AnalyticsSummaryDto.MonthlyTrendDto;
import com.inventiq.dto.AnalyticsSummaryDto.ProductPerformanceDto;
import com.inventiq.entity.Product;
import com.inventiq.entity.Sale;
import com.inventiq.mapper.EntityMapper;
import com.inventiq.repository.ProductRepository;
import com.inventiq.repository.SaleRepository;
import com.inventiq.util.StockHealthCalculator;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AnalyticsService {

    private static final List<String> MONTHS = List.of(
            "Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec"
    );

    private final ProductRepository productRepository;
    private final SaleRepository saleRepository;
    private final EntityMapper mapper;

    public AnalyticsService(ProductRepository productRepository, SaleRepository saleRepository, EntityMapper mapper) {
        this.productRepository = productRepository;
        this.saleRepository = saleRepository;
        this.mapper = mapper;
    }

    @Transactional(readOnly = true)
    public AnalyticsSummaryDto getSummary(String userId) {
        List<Product> products = productRepository.findAllByUser_IdOrderByCreatedAtDesc(userId);
        List<Sale> sales = saleRepository.findAllByUser_IdOrderByCreatedAtAsc(userId);

        if (products.isEmpty()) {
            return new AnalyticsSummaryDto(
                    0, 0L, BigDecimal.ZERO,
                    0, 0, 0, 0,
                    null, 0, null, null,
                    List.of(), buildMonthlyTrends(products, sales), List.of()
            );
        }

        List<Integer> resolvedStocks = new ArrayList<>();
        Map<String, List<Integer>> historyMap = new LinkedHashMap<>();
        for (Product p : products) {
            List<Integer> hist = mapper.readHistoryList(p.getHistoryJson());
            historyMap.put(p.getId(), hist);
            int resolved = StockHealthCalculator.resolveCurrentStock(p.getCurrentStock());
            if (resolved > 0) {
                resolvedStocks.add(resolved);
            }
        }

        double globalAvgStock = resolvedStocks.isEmpty()
                ? 0.0
                : resolvedStocks.stream().mapToInt(Integer::intValue).average().orElse(0.0);

        long totalStockUnits = 0;
        BigDecimal totalInventoryValue = BigDecimal.ZERO;
        int inStockCount = 0;
        int lowStockCount = 0;
        int excessStockCount = 0;
        int outOfStockCount = 0;

        List<Integer> probabilities = new ArrayList<>();
        Map<String, CategoryAccumulator> categoryMap = new LinkedHashMap<>();
        List<ProductPerformanceDto> performanceList = new ArrayList<>();

        for (Product p : products) {
            List<Integer> hist = historyMap.get(p.getId());
            int currentStock = StockHealthCalculator.resolveCurrentStock(p.getCurrentStock());
            int safeMin = StockHealthCalculator.resolveSafeMinStock(p.getMinStock(), currentStock);
            String health = StockHealthCalculator.getHealthStatus(currentStock, safeMin);

            totalStockUnits += currentStock;
            BigDecimal itemValue = (p.getPrice() != null ? p.getPrice() : BigDecimal.ZERO)
                    .multiply(BigDecimal.valueOf(currentStock));
            totalInventoryValue = totalInventoryValue.add(itemValue);

            switch (health) {
                case "No Stock" -> outOfStockCount++;
                case "Low Stock" -> lowStockCount++;
                case "In Stock" -> inStockCount++;
                case "Excess Stock" -> excessStockCount++;
                default -> {}
            }

            CategoryAccumulator catAcc = categoryMap.computeIfAbsent(
                    p.getCategory(), k -> new CategoryAccumulator()
            );
            catAcc.totalStock += currentStock;
            catAcc.productCount++;
            catAcc.totalValue = catAcc.totalValue.add(itemValue);

            DemandStats stats = computeDemandPrediction(hist);
            if (stats.probability != null) {
                probabilities.add(stats.probability);
            }

            Integer percentFromAvg = globalAvgStock > 0
                    ? (int) Math.round(((currentStock - globalAvgStock) / globalAvgStock) * 100.0)
                    : null;

            performanceList.add(new ProductPerformanceDto(
                    p.getId(),
                    p.getName(),
                    p.getSku(),
                    p.getCategory(),
                    currentStock,
                    safeMin,
                    health,
                    stats.trendValue,
                    stats.trendLabel,
                    stats.probability,
                    percentFromAvg
            ));
        }

        Integer stockLevelPct = Math.round((inStockCount * 100.0f) / products.size());
        int optimizationScore = Math.max(0, Math.min(100, 100 - ((lowStockCount + outOfStockCount) * 5 + excessStockCount * 3)));

        Double avgConfidence = probabilities.stream().filter(v -> v > 0).findAny().isPresent()
                ? Math.round(probabilities.stream().filter(v -> v > 0).mapToInt(Integer::intValue).average().orElse(0.0) * 10.0) / 10.0
                : null;

        Integer demandForecastPct = !probabilities.isEmpty()
                ? (int) Math.round(probabilities.stream().mapToInt(Integer::intValue).average().orElse(0.0))
                : null;

        List<CategoryDistributionDto> categories = categoryMap.entrySet().stream()
                .map(e -> new CategoryDistributionDto(
                        e.getKey(),
                        e.getValue().totalStock,
                        e.getValue().productCount,
                        e.getValue().totalValue
                ))
                .toList();

        return new AnalyticsSummaryDto(
                products.size(),
                totalStockUnits,
                totalInventoryValue,
                inStockCount,
                lowStockCount,
                excessStockCount,
                outOfStockCount,
                stockLevelPct,
                optimizationScore,
                avgConfidence,
                demandForecastPct,
                categories,
                buildMonthlyTrends(products, sales),
                performanceList
        );
    }

    private List<MonthlyTrendDto> buildMonthlyTrends(List<Product> products, List<Sale> sales) {
        Long[] actualPerMonth = new Long[12];
        for (int i = 0; i < 12; i++) {
            long total = 0;
            boolean hasData = false;
            for (Product p : products) {
                List<Integer> hist = mapper.readHistoryList(p.getHistoryJson());
                if (i < hist.size() && hist.get(i) != null) {
                    total += hist.get(i);
                    hasData = true;
                }
            }
            actualPerMonth[i] = hasData ? total : null;
        }

        boolean anyProductHistory = false;
        for (Long val : actualPerMonth) {
            if (val != null) {
                anyProductHistory = true;
                break;
            }
        }

        if (!anyProductHistory && !sales.isEmpty()) {
            for (Sale sale : sales) {
                for (int i = 0; i < MONTHS.size(); i++) {
                    if (MONTHS.get(i).equalsIgnoreCase(sale.getDate())) {
                        long val = sale.getActual().longValue();
                        actualPerMonth[i] = (actualPerMonth[i] == null ? 0L : actualPerMonth[i]) + val;
                    }
                }
            }
        }

        List<MonthlyTrendDto> result = new ArrayList<>(12);
        for (int i = 0; i < 12; i++) {
            Long val = actualPerMonth[i];
            Long predicted = null;
            if (val != null) {
                if (i == 0 || actualPerMonth[i - 1] == null) {
                    predicted = val;
                } else {
                    long trend = val - actualPerMonth[i - 1];
                    predicted = Math.max(0L, Math.round(val + trend * 0.8 + i * 5.0));
                }
            }
            result.add(new MonthlyTrendDto(MONTHS.get(i), val, predicted));
        }
        return result;
    }

    private DemandStats computeDemandPrediction(List<Integer> history) {
        if (history == null || history.size() < 2) {
            return new DemandStats(null, "Stable", null);
        }
        List<Integer> valid = history.stream().filter(v -> v != null && v >= 0).toList();
        if (valid.size() < 2) {
            return new DemandStats(null, "Stable", null);
        }
        int last = valid.get(valid.size() - 1);
        int prev = valid.get(valid.size() - 2);
        int trend = last - prev;
        int probability = Math.min(100, Math.abs(trend) * 2);
        String label = trend > 0 ? "Increasing" : (trend < 0 ? "Decreasing" : "Stable");
        return new DemandStats(trend, label, probability);
    }

    private static class CategoryAccumulator {
        long totalStock = 0;
        int productCount = 0;
        BigDecimal totalValue = BigDecimal.ZERO;
    }

    private record DemandStats(Integer trendValue, String trendLabel, Integer probability) {}
}
