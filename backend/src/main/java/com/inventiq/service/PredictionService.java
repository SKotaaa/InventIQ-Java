package com.inventiq.service;

import com.inventiq.dto.DemandPredictionRequest;
import com.inventiq.dto.DemandPredictionResponse;
import com.inventiq.dto.HistoricalPointDto;
import com.inventiq.dto.PredictionDto;
import com.inventiq.entity.Prediction;
import com.inventiq.entity.User;
import com.inventiq.exception.BadRequestException;
import com.inventiq.exception.ResourceNotFoundException;
import com.inventiq.integration.GeminiIntegrationService;
import com.inventiq.mapper.EntityMapper;
import com.inventiq.repository.PredictionRepository;
import com.inventiq.repository.UserRepository;
import com.inventiq.validation.FileUploadValidator;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

@Service
public class PredictionService {

    private static final List<String> VALID_MONTHS = List.of(
            "Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec"
    );

    private static final Map<String, String> MONTH_ALIASES = Map.ofEntries(
            Map.entry("january", "Jan"), Map.entry("jan", "Jan"), Map.entry("jan24", "Jan"), Map.entry("jan25", "Jan"),
            Map.entry("february", "Feb"), Map.entry("feb", "Feb"), Map.entry("feb24", "Feb"), Map.entry("feb25", "Feb"),
            Map.entry("march", "Mar"), Map.entry("mar", "Mar"), Map.entry("mar24", "Mar"), Map.entry("mar25", "Mar"),
            Map.entry("april", "Apr"), Map.entry("apr", "Apr"), Map.entry("apr24", "Apr"), Map.entry("apr25", "Apr"),
            Map.entry("may", "May"), Map.entry("may24", "May"), Map.entry("may25", "May"),
            Map.entry("june", "Jun"), Map.entry("jun", "Jun"), Map.entry("jun24", "Jun"), Map.entry("jun25", "Jun"),
            Map.entry("july", "Jul"), Map.entry("jul", "Jul"), Map.entry("july24", "Jul"), Map.entry("july25", "Jul"),
            Map.entry("august", "Aug"), Map.entry("aug", "Aug"), Map.entry("aug24", "Aug"), Map.entry("aug25", "Aug"),
            Map.entry("september", "Sep"), Map.entry("sep", "Sep"), Map.entry("sep24", "Sep"), Map.entry("sep25", "Sep"),
            Map.entry("october", "Oct"), Map.entry("oct", "Oct"), Map.entry("oct24", "Oct"), Map.entry("oct25", "Oct"),
            Map.entry("november", "Nov"), Map.entry("nov", "Nov"), Map.entry("nov24", "Nov"), Map.entry("nov25", "Nov"),
            Map.entry("december", "Dec"), Map.entry("dec", "Dec"), Map.entry("dec24", "Dec"), Map.entry("dec25", "Dec")
    );

    private static final List<String> PRODUCT_ALIASES = List.of("productname", "product", "name", "item", "productid");
    private static final List<String> MONTH_COL_ALIASES = List.of("month", "months", "date", "period", "time");
    private static final List<String> NUMERIC_PRIORITY = List.of(
            "sales", "demand", "quantity", "stock", "units", "price", "amount", "value", "values", "count"
    );

    private final PredictionRepository predictionRepository;
    private final UserRepository userRepository;
    private final SpreadsheetImportExportService spreadsheetService;
    private final FileUploadValidator fileUploadValidator;
    private final GeminiIntegrationService geminiIntegrationService;
    private final ActivityService activityService;
    private final EntityMapper mapper;

    public PredictionService(
            PredictionRepository predictionRepository,
            UserRepository userRepository,
            SpreadsheetImportExportService spreadsheetService,
            FileUploadValidator fileUploadValidator,
            GeminiIntegrationService geminiIntegrationService,
            ActivityService activityService,
            EntityMapper mapper) {
        this.predictionRepository = predictionRepository;
        this.userRepository = userRepository;
        this.spreadsheetService = spreadsheetService;
        this.fileUploadValidator = fileUploadValidator;
        this.geminiIntegrationService = geminiIntegrationService;
        this.activityService = activityService;
        this.mapper = mapper;
    }

    @Transactional(readOnly = true)
    public List<PredictionDto> getPredictions(String userId) {
        return predictionRepository.findAllByUser_IdOrderByCreatedAtDesc(userId)
                .stream()
                .map(mapper::toPredictionDto)
                .toList();
    }

    @Transactional(readOnly = true)
    public Prediction getOwnedPrediction(String userId, String id) {
        return predictionRepository.findByIdAndUser_Id(id, userId)
                .orElseThrow(() -> new ResourceNotFoundException("Prediction record not found"));
    }

    public DemandPredictionResponse generateDemandPrediction(String userId, DemandPredictionRequest request) {
        return geminiIntegrationService.predictDemand(userId, request);
    }

    @Transactional
    public List<PredictionDto> uploadPredictionData(String userId, MultipartFile file) {
        String ext = fileUploadValidator.validateSpreadsheet(file);
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));

        List<Map<String, String>> data = spreadsheetService.parseSpreadsheetRows(file, ext);
        if (data.isEmpty()) {
            throw new BadRequestException("Invalid file format. Please upload valid CSV/Excel.");
        }

        List<String> headers = new ArrayList<>(data.get(0).keySet());
        List<String> normalizedKeys = headers.stream().map(this::normalizeKey).toList();

        boolean hasMonthHeaders = headers.stream().anyMatch(h -> getMonthKey(h) != null);
        int monthColIdx = findIndexIn(normalizedKeys, MONTH_COL_ALIASES);
        int productColIdx = findIndexIn(normalizedKeys, PRODUCT_ALIASES);

        int bestNumericIdx = -1;
        for (String priorityKey : NUMERIC_PRIORITY) {
            for (int i = 0; i < normalizedKeys.size(); i++) {
                String k = normalizedKeys.get(i);
                if (k.equals(priorityKey) || k.contains(priorityKey)) {
                    bestNumericIdx = i;
                    break;
                }
            }
            if (bestNumericIdx != -1) break;
        }
        if (bestNumericIdx == -1) {
            for (int i = 1; i < headers.size(); i++) {
                if (parseDoubleOrNull(data.get(0).get(headers.get(i))) != null) {
                    bestNumericIdx = i;
                    break;
                }
            }
        }

        String mode;
        if (hasMonthHeaders) {
            mode = "TIME_SERIES";
        } else if (monthColIdx != -1 && bestNumericIdx != -1) {
            mode = "NORMALIZED";
        } else if (normalizedKeys.stream().anyMatch(k -> List.of("stock", "inventory", "price", "status").contains(k))) {
            mode = "INVENTORY";
        } else {
            mode = "GENERIC";
        }

        Map<String, ProductSeriesAccumulator> productMap = new LinkedHashMap<>();
        for (Map<String, String> row : data) {
            String rawName = productColIdx != -1 ? row.get(headers.get(productColIdx)) : row.get(headers.get(0));
            if (rawName == null || rawName.isBlank()) {
                continue;
            }
            String normName = rawName.trim().toLowerCase(Locale.ROOT);
            ProductSeriesAccumulator acc = productMap.computeIfAbsent(normName, k -> {
                String ds = ("TIME_SERIES".equals(mode) || "NORMALIZED".equals(mode))
                        ? "historical"
                        : ("INVENTORY".equals(mode) ? "inventory" : "generic");
                return new ProductSeriesAccumulator(rawName.trim(), ds);
            });

            if ("TIME_SERIES".equals(mode)) {
                for (String h : headers) {
                    String mKey = getMonthKey(h);
                    Double val = parseDoubleOrNull(row.get(h));
                    if (mKey != null && val != null) {
                        acc.months.merge(mKey, val, Double::sum);
                    }
                }
            } else if ("NORMALIZED".equals(mode)) {
                String mKey = getMonthKey(row.get(headers.get(monthColIdx)));
                Double val = parseDoubleOrNull(row.get(headers.get(bestNumericIdx)));
                if (mKey != null && val != null) {
                    acc.months.merge(mKey, val, Double::sum);
                }
            } else if (bestNumericIdx != -1) {
                Double val = parseDoubleOrNull(row.get(headers.get(bestNumericIdx)));
                if (val != null) {
                    acc.baseValue += val;
                }
            }
        }

        List<Prediction> savedEntities = new ArrayList<>();
        for (ProductSeriesAccumulator acc : productMap.values()) {
            List<HistoricalPointDto> historicalData = new ArrayList<>();
            List<Double> values = new ArrayList<>();

            if ("historical".equals(acc.dataSource)) {
                for (String m : VALID_MONTHS) {
                    Double val = acc.months.get(m);
                    Integer intVal = val != null ? (int) Math.round(val) : null;
                    historicalData.add(new HistoricalPointDto(m, intVal));
                    if (val != null) {
                        values.add(val);
                    }
                }
            } else if (acc.baseValue > 0) {
                int base = (int) Math.round(acc.baseValue);
                historicalData.add(new HistoricalPointDto("Jan", base));
                values.add((double) base);
            }

            if (values.isEmpty()) {
                continue;
            }

            double lastValue = values.get(values.size() - 1);
            double trendVal = values.size() >= 2 ? lastValue - values.get(values.size() - 2) : 0.0;

            double pointsScore = values.size() >= 6 ? 100.0 : (values.size() >= 3 ? 75.0 : 50.0);
            double mean = values.stream().mapToDouble(Double::doubleValue).average().orElse(1.0);
            double variance = values.stream().mapToDouble(v -> Math.pow(v - mean, 2)).average().orElse(0.0);
            double cv = Math.sqrt(variance) / (mean == 0 ? 1.0 : mean);
            double consistencyScore = Math.max(0.0, 100.0 * (1.0 - cv));
            double sourceScore = "historical".equals(acc.dataSource) ? 100.0 : ("inventory".equals(acc.dataSource) ? 80.0 : 60.0);

            int finalConfidence = (int) Math.round((pointsScore * 0.5) + (consistencyScore * 0.3) + (sourceScore * 0.2));
            finalConfidence = Math.min(98, Math.max(40, finalConfidence));

            String finalTrend = calculateTrend(values);
            int predictedValue = (int) Math.round(Math.max(0.0, lastValue + (trendVal * 0.4)));
            int suggestedStock = (int) Math.round(predictedValue * 1.2);
            String dataQuality = ("historical".equals(acc.dataSource) && values.size() >= 6)
                    ? "high"
                    : (values.size() >= 3 ? "medium" : "low");

            Prediction entity = new Prediction();
            entity.setUser(user);
            entity.setProductName(acc.displayName);
            entity.setHistoricalDataJson(mapper.writeHistoricalPoints(historicalData));
            entity.setPredictedValue(predictedValue);
            entity.setConfidence(finalConfidence);
            entity.setSuggestedStock(suggestedStock);
            entity.setTrend(finalTrend);
            entity.setDataSource(acc.dataSource);
            entity.setDataQuality(dataQuality);
            entity.setAiPowered(false);
            entity.setAiSummary("Statistical momentum forecast derived from uploaded " + ext.toUpperCase(Locale.ROOT) + " dataset.");

            savedEntities.add(predictionRepository.save(entity));
        }

        if (savedEntities.isEmpty()) {
            throw new BadRequestException("Invalid file format. Please upload valid CSV/Excel.");
        }

        activityService.log(user, "forecast_update", "Forecast Dataset Uploaded",
                "Processed " + savedEntities.size() + " demand forecast models.", "success");

        return savedEntities.stream().map(mapper::toPredictionDto).toList();
    }

    @Transactional
    public void clearAll(String userId) {
        predictionRepository.deleteAllByUser_Id(userId);
    }

    @Transactional
    public void deleteSingle(String userId, String id) {
        Prediction prediction = getOwnedPrediction(userId, id);
        predictionRepository.delete(prediction);
    }

    private String calculateTrend(List<Double> values) {
        if (values.size() < 2) return "Stable";
        double last = values.get(values.size() - 1);
        double prev = values.get(values.size() - 2);
        double diff = (last - prev) / (prev == 0 ? 1.0 : prev);

        double mean = values.stream().mapToDouble(Double::doubleValue).average().orElse(1.0);
        double variance = values.stream().mapToDouble(v -> Math.pow(v - mean, 2)).average().orElse(0.0);
        double cv = Math.sqrt(variance) / (mean == 0 ? 1.0 : mean);

        if (cv > 0.4) return "Volatile";
        if (diff > 0.05) return "Increasing";
        if (diff < -0.05) return "Decreasing";
        return "Stable";
    }

    private String normalizeKey(String key) {
        return key == null ? "" : key.trim().toLowerCase(Locale.ROOT).replaceAll("[\\s\\-_]", "");
    }

    private String getMonthKey(String val) {
        if (val == null || val.isBlank()) return null;
        return MONTH_ALIASES.get(normalizeKey(val));
    }

    private int findIndexIn(List<String> keys, List<String> targets) {
        for (int i = 0; i < keys.size(); i++) {
            if (targets.contains(keys.get(i))) {
                return i;
            }
        }
        return -1;
    }

    private Double parseDoubleOrNull(String val) {
        if (val == null || val.isBlank()) return null;
        try {
            return Double.parseDouble(val.replace(",", "").trim());
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private static class ProductSeriesAccumulator {
        final String displayName;
        final String dataSource;
        final Map<String, Double> months = new LinkedHashMap<>();
        double baseValue = 0.0;

        ProductSeriesAccumulator(String displayName, String dataSource) {
            this.displayName = displayName;
            this.dataSource = dataSource;
        }
    }
}
