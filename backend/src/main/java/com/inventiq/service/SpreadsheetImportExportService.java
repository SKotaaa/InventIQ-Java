package com.inventiq.service;

import com.inventiq.dto.BulkImportSummaryDto;
import com.inventiq.dto.ProductDto;
import com.inventiq.entity.Product;
import com.inventiq.entity.Sale;
import com.inventiq.entity.User;
import com.inventiq.exception.BadRequestException;
import com.inventiq.exception.ResourceNotFoundException;
import com.inventiq.mapper.EntityMapper;
import com.inventiq.repository.ProductRepository;
import com.inventiq.repository.SaleRepository;
import com.inventiq.repository.UserRepository;
import com.inventiq.util.CsvCellSanitizer;
import com.inventiq.util.StockHealthCalculator;
import com.inventiq.validation.FileUploadValidator;
import com.opencsv.CSVReaderHeaderAware;
import com.opencsv.CSVWriter;
import java.io.ByteArrayOutputStream;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.DataFormatter;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.ss.usermodel.WorkbookFactory;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

@Service
public class SpreadsheetImportExportService {

    private static final List<String> MONTHS = List.of(
            "jan", "feb", "mar", "apr", "may", "jun", "jul", "aug", "sep", "oct", "nov", "dec"
    );

    private static final Map<String, String> MONTH_VARIANTS = Map.ofEntries(
            Map.entry("january", "jan"), Map.entry("february", "feb"), Map.entry("march", "mar"),
            Map.entry("april", "apr"), Map.entry("may", "may"), Map.entry("june", "jun"),
            Map.entry("july", "jul"), Map.entry("august", "aug"), Map.entry("september", "sep"),
            Map.entry("october", "oct"), Map.entry("november", "nov"), Map.entry("december", "dec")
    );

    private static final Map<String, Integer> MONTH_INDEX = Map.ofEntries(
            Map.entry("jan", 0), Map.entry("feb", 1), Map.entry("mar", 2),
            Map.entry("apr", 3), Map.entry("may", 4), Map.entry("jun", 5),
            Map.entry("jul", 6), Map.entry("aug", 7), Map.entry("sep", 8),
            Map.entry("oct", 9), Map.entry("nov", 10), Map.entry("dec", 11)
    );

    private final ProductRepository productRepository;
    private final SaleRepository saleRepository;
    private final UserRepository userRepository;
    private final ProductService productService;
    private final ActivityService activityService;
    private final FileUploadValidator fileUploadValidator;
    private final EntityMapper mapper;

    public SpreadsheetImportExportService(
            ProductRepository productRepository,
            SaleRepository saleRepository,
            UserRepository userRepository,
            ProductService productService,
            ActivityService activityService,
            FileUploadValidator fileUploadValidator,
            EntityMapper mapper) {
        this.productRepository = productRepository;
        this.saleRepository = saleRepository;
        this.userRepository = userRepository;
        this.productService = productService;
        this.activityService = activityService;
        this.fileUploadValidator = fileUploadValidator;
        this.mapper = mapper;
    }

    @Transactional
    public BulkImportSummaryDto importProducts(String userId, MultipartFile file) {
        String ext = fileUploadValidator.validateSpreadsheet(file);
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));

        List<Map<String, String>> rawRows = parseSpreadsheetRows(file, ext);
        if (rawRows.isEmpty()) {
            throw new BadRequestException("No data rows found in the uploaded file");
        }

        Map<String, List<Map<String, String>>> groupedByProduct = new LinkedHashMap<>();
        List<String> invalidRows = new ArrayList<>();
        int skippedCount = 0;

        for (int i = 0; i < rawRows.size(); i++) {
            Map<String, String> nr = normalizeRow(rawRows.get(i));
            if (nr.isEmpty()) {
                skippedCount++;
                continue;
            }
            String name = firstNonBlank(nr, "name", "product", "productname", "item", "itemname", "title", "description", "label");
            if (name == null) {
                skippedCount++;
                invalidRows.add("Row " + (i + 2) + ": Missing product name");
                continue;
            }
            groupedByProduct.computeIfAbsent(name, k -> new ArrayList<>()).add(nr);
        }

        Set<String> existingSkus = new HashSet<>();
        for (Product existing : productRepository.findAllByUser_IdOrderByCreatedAtDesc(userId)) {
            if (existing.getSku() != null) {
                existingSkus.add(existing.getSku().trim().toUpperCase(Locale.ROOT));
            }
        }

        List<String> duplicateSkus = new ArrayList<>();
        List<ProductDto> importedDtos = new ArrayList<>();
        Map<String, Double> monthlySalesAgg = new LinkedHashMap<>();
        long totalStockUploaded = 0;
        int salesDataPoints = 0;

        for (Map.Entry<String, List<Map<String, String>>> entry : groupedByProduct.entrySet()) {
            String productName = entry.getKey();
            List<Map<String, String>> rows = entry.getValue();

            AggregatedProduct agg = aggregateProductData(productName, rows);
            if (agg == null) {
                skippedCount++;
                invalidRows.add("Product '" + productName + "': No valid stock or monthly history found");
                continue;
            }

            String skuKey = agg.sku.trim().toUpperCase(Locale.ROOT);
            if (existingSkus.contains(skuKey)) {
                duplicateSkus.add(agg.sku);
                skippedCount++;
                continue;
            }
            existingSkus.add(skuKey);

            Product product = new Product();
            product.setUser(user);
            product.setName(agg.name);
            product.setSku(agg.sku);
            product.setCategory(agg.category);
            product.setCurrentStock(agg.currentStock);
            product.setMinStock(agg.minStock);
            product.setPrice(BigDecimal.valueOf(agg.price));
            product.setStatus(StockHealthCalculator.getHealthStatus(agg.currentStock, agg.minStock));
            product.setPrediction(agg.prediction);
            product.setConfidence(agg.confidence);
            product.setTrend(agg.trend);
            product.setHistoryJson(mapper.writeHistoryList(agg.history));
            product.setImage(agg.image != null ? agg.image : "");
            product.setLastUpdated(Instant.now());

            Product saved = productRepository.save(product);
            productService.recordStockHistory(user, saved, 0, agg.currentStock, "Imported via " + ext.toUpperCase(Locale.ROOT));
            importedDtos.add(mapper.toProductDto(saved));
            totalStockUploaded += agg.currentStock;

            for (Map.Entry<String, Double> mEntry : agg.salesByMonth.entrySet()) {
                String capMonth = capitalize(mEntry.getKey());
                monthlySalesAgg.merge(capMonth, mEntry.getValue(), Double::sum);
                salesDataPoints++;
            }
        }

        if (importedDtos.isEmpty() && duplicateSkus.isEmpty()) {
            throw new BadRequestException("Invalid file: could not extract valid numeric stock or time-series history");
        }

        for (Map.Entry<String, Double> saleEntry : monthlySalesAgg.entrySet()) {
            Sale sale = new Sale();
            sale.setUser(user);
            sale.setDate(saleEntry.getKey());
            sale.setActual(BigDecimal.valueOf(saleEntry.getValue()));
            sale.setPredicted(BigDecimal.valueOf(Math.round(saleEntry.getValue() * 1.05)));
            saleRepository.save(sale);
        }

        if (!importedDtos.isEmpty()) {
            activityService.log(
                    user,
                    "inventory_change",
                    "Bulk Upload",
                    "Uploaded " + importedDtos.size() + " products via " + ext.toUpperCase(Locale.ROOT) + ".",
                    "success"
            );
        }

        return new BulkImportSummaryDto(
                importedDtos.size(),
                skippedCount,
                duplicateSkus.size(),
                salesDataPoints,
                totalStockUploaded,
                duplicateSkus,
                invalidRows,
                importedDtos
        );
    }

    public byte[] exportProductsToCsv(String userId) {
        List<Product> products = productRepository.findAllByUser_IdOrderByCreatedAtDesc(userId);
        try (ByteArrayOutputStream out = new ByteArrayOutputStream();
             OutputStreamWriter osw = new OutputStreamWriter(out, StandardCharsets.UTF_8);
             CSVWriter writer = new CSVWriter(osw)) {
            writer.writeNext(new String[]{"Name", "SKU", "Category", "Stock", "MinStock", "Price", "Status", "Prediction", "Confidence"});
            for (Product p : products) {
                writer.writeNext(new String[]{
                        CsvCellSanitizer.protectFormula(p.getName()),
                        CsvCellSanitizer.protectFormula(p.getSku()),
                        CsvCellSanitizer.protectFormula(p.getCategory()),
                        String.valueOf(p.getCurrentStock()),
                        String.valueOf(StockHealthCalculator.resolveSafeMinStock(p.getMinStock(), p.getCurrentStock())),
                        p.getPrice() != null ? p.getPrice().toPlainString() : "0",
                        CsvCellSanitizer.protectFormula(
                                StockHealthCalculator.getHealthStatus(p.getCurrentStock(), p.getMinStock())),
                        String.valueOf(p.getPrediction()),
                        String.valueOf(p.getConfidence())
                });
            }
            writer.flush();
            return out.toByteArray();
        } catch (Exception e) {
            throw new IllegalStateException("Failed to export inventory CSV", e);
        }
    }

    public byte[] exportProductsToExcel(String userId) {
        List<Product> products = productRepository.findAllByUser_IdOrderByCreatedAtDesc(userId);
        try (Workbook workbook = new XSSFWorkbook(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Sheet sheet = workbook.createSheet("Inventory");
            String[] headers = {"Name", "SKU", "Category", "Stock", "MinStock", "Price", "Status", "Prediction", "Confidence"};
            Row headerRow = sheet.createRow(0);
            for (int i = 0; i < headers.length; i++) {
                headerRow.createCell(i).setCellValue(headers[i]);
            }

            int rowIdx = 1;
            for (Product p : products) {
                Row row = sheet.createRow(rowIdx++);
                row.createCell(0).setCellValue(p.getName());
                row.createCell(1).setCellValue(p.getSku());
                row.createCell(2).setCellValue(p.getCategory());
                row.createCell(3).setCellValue(p.getCurrentStock());
                row.createCell(4).setCellValue(StockHealthCalculator.resolveSafeMinStock(p.getMinStock(), p.getCurrentStock()));
                row.createCell(5).setCellValue(p.getPrice() != null ? p.getPrice().doubleValue() : 0.0);
                row.createCell(6).setCellValue(StockHealthCalculator.getHealthStatus(p.getCurrentStock(), p.getMinStock()));
                row.createCell(7).setCellValue(p.getPrediction());
                row.createCell(8).setCellValue(p.getConfidence());
            }

            for (int i = 0; i < headers.length; i++) {
                sheet.autoSizeColumn(i);
            }
            workbook.write(out);
            return out.toByteArray();
        } catch (Exception e) {
            throw new IllegalStateException("Failed to export inventory Excel file", e);
        }
    }

    public List<Map<String, String>> parseSpreadsheetRows(MultipartFile file, String ext) {
        try {
            if ("csv".equalsIgnoreCase(ext)) {
                List<Map<String, String>> rows = new ArrayList<>();
                try (CSVReaderHeaderAware reader = new CSVReaderHeaderAware(
                        new InputStreamReader(file.getInputStream(), StandardCharsets.UTF_8))) {
                    Map<String, String> row;
                    while ((row = reader.readMap()) != null) {
                        rows.add(row);
                    }
                }
                return rows;
            }

            List<Map<String, String>> rows = new ArrayList<>();
            DataFormatter formatter = new DataFormatter();
            try (Workbook workbook = WorkbookFactory.create(file.getInputStream())) {
                Sheet sheet = workbook.getSheetAt(0);
                if (sheet == null || sheet.getPhysicalNumberOfRows() < 2) {
                    return rows;
                }
                Row headerRow = sheet.getRow(sheet.getFirstRowNum());
                if (headerRow == null) {
                    return rows;
                }
                List<String> headers = new ArrayList<>();
                int lastCol = headerRow.getLastCellNum();
                for (int c = 0; c < lastCol; c++) {
                    Cell cell = headerRow.getCell(c);
                    headers.add(cell != null ? formatter.formatCellValue(cell).trim() : "");
                }

                for (int r = sheet.getFirstRowNum() + 1; r <= sheet.getLastRowNum(); r++) {
                    Row dataRow = sheet.getRow(r);
                    if (dataRow == null) {
                        continue;
                    }
                    Map<String, String> map = new LinkedHashMap<>();
                    boolean hasAnyValue = false;
                    for (int c = 0; c < headers.size(); c++) {
                        String header = headers.get(c);
                        if (header.isBlank()) {
                            continue;
                        }
                        Cell cell = dataRow.getCell(c);
                        String val = cell != null ? formatter.formatCellValue(cell).trim() : "";
                        if (!val.isBlank()) {
                            hasAnyValue = true;
                        }
                        map.put(header, val);
                    }
                    if (hasAnyValue) {
                        rows.add(map);
                    }
                }
            }
            return rows;
        } catch (BadRequestException e) {
            throw e;
        } catch (Exception e) {
            throw new BadRequestException("Failed to parse " + ext.toUpperCase(Locale.ROOT) + " file: " + e.getMessage());
        }
    }

    public static String normalizeHeader(String header) {
        if (header == null) {
            return "";
        }
        return header.toLowerCase(Locale.ROOT).trim().replaceAll("[^a-z0-9]", "");
    }

    public static String detectMonth(String normalizedHeader) {
        if (normalizedHeader == null || normalizedHeader.isBlank()) {
            return null;
        }
        if (MONTHS.contains(normalizedHeader)) {
            return normalizedHeader;
        }
        if (MONTH_VARIANTS.containsKey(normalizedHeader)) {
            return MONTH_VARIANTS.get(normalizedHeader);
        }
        for (String m : MONTHS) {
            if (normalizedHeader.equals(m) || normalizedHeader.startsWith(m)) {
                return m;
            }
        }
        return null;
    }

    private Map<String, String> normalizeRow(Map<String, String> row) {
        Map<String, String> normalized = new LinkedHashMap<>();
        if (row == null) {
            return normalized;
        }
        for (Map.Entry<String, String> e : row.entrySet()) {
            String key = normalizeHeader(e.getKey());
            if (!key.isBlank() && e.getValue() != null) {
                normalized.put(key, e.getValue().trim());
            }
        }
        return normalized;
    }

    private AggregatedProduct aggregateProductData(String name, List<Map<String, String>> rows) {
        Map<String, Double> salesAgg = new LinkedHashMap<>();
        String sku = "";
        String category = "General";
        int currentStock = 0;
        int minStock = 0;
        double price = 0.0;
        String image = "";
        String trend = "Stable";
        Integer prediction = null;
        Integer confidence = null;

        for (Map<String, String> nr : rows) {
            if (sku.isBlank()) {
                String foundSku = firstNonBlank(nr, "sku", "productid", "id");
                if (foundSku != null) sku = foundSku;
            }
            if ("General".equals(category)) {
                String foundCat = firstNonBlank(nr, "category", "type");
                if (foundCat != null) category = foundCat;
            }
            if (image.isBlank()) {
                String foundImg = firstNonBlank(nr, "image");
                if (foundImg != null) image = foundImg;
            }

            currentStock = Math.max(currentStock, parseIntSafe(firstNonBlank(nr, "currentstock", "stock", "quantity", "qty")));
            minStock = Math.max(minStock, parseIntSafe(firstNonBlank(nr, "minstock", "minimumstock")));
            price = Math.max(price, parseDoubleSafe(firstNonBlank(nr, "price", "cost", "value")));

            String rowMonth = normalizeHeader(nr.getOrDefault("month", ""));
            if (MONTHS.contains(rowMonth)) {
                double rowSales = parseDoubleSafe(firstNonBlank(nr, "sales", "demand", "quantity", "stock", "units", "price"));
                if (rowSales > 0) {
                    salesAgg.merge(rowMonth, rowSales, Double::sum);
                }
            }

            for (Map.Entry<String, String> col : nr.entrySet()) {
                String key = col.getKey();
                if ("month".equals(key)) {
                    continue;
                }
                String detected = detectMonth(key);
                if (detected != null) {
                    double val = parseDoubleSafe(col.getValue());
                    if (val > 0) {
                        salesAgg.merge(detected, val, Double::sum);
                    }
                }
            }

            if (prediction == null) {
                int pVal = parseIntSafe(firstNonBlank(nr, "prediction", "predicteddemand"));
                if (pVal > 0) prediction = pVal;
            }
            if (confidence == null) {
                int cVal = parseIntSafe(nr.get("confidence"));
                if (cVal > 0) confidence = cVal;
            }
            if (nr.containsKey("trend") && !nr.get("trend").isBlank()) {
                trend = nr.get("trend");
            }
        }

        if (sku.isBlank()) {
            sku = "SKU-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase(Locale.ROOT);
        }

        List<Integer> history = new ArrayList<>(Arrays.asList(new Integer[12]));
        boolean hasExplicitHistory = false;
        for (Map.Entry<String, Double> e : salesAgg.entrySet()) {
            Integer idx = MONTH_INDEX.get(e.getKey());
            if (idx != null) {
                history.set(idx, (int) Math.round(e.getValue()));
                hasExplicitHistory = true;
            }
        }

        if (currentStock == 0 && hasExplicitHistory) {
            for (int i = 11; i >= 0; i--) {
                if (history.get(i) != null) {
                    currentStock = history.get(i);
                    break;
                }
            }
        }

        if (!hasExplicitHistory) {
            if (currentStock == 0) {
                for (Map<String, String> nr : rows) {
                    int fallbackVal = parseIntSafe(firstNonBlank(nr, "stock", "quantity", "units"));
                    if (fallbackVal > 0) {
                        currentStock = Math.max(currentStock, fallbackVal);
                        break;
                    }
                }
            }
            if (currentStock == 0) {
                return null;
            }
            for (int i = 0; i < 12; i++) {
                history.set(i, currentStock);
            }
        }

        if (prediction == null) {
            for (int i = 11; i >= 0; i--) {
                if (history.get(i) != null && history.get(i) > 0) {
                    prediction = history.get(i);
                    break;
                }
            }
            if (prediction == null) {
                prediction = currentStock > 0 ? currentStock : 0;
            }
        }

        if (confidence == null) {
            confidence = prediction > 0 ? 85 : 0;
        }
        if ("Stable".equals(trend)) {
            if (prediction > currentStock) trend = "High";
            else if (prediction < currentStock * 0.5) trend = "Declining";
        }

        return new AggregatedProduct(name, sku, category, currentStock, minStock, price, image, prediction, confidence, trend, history, salesAgg);
    }

    private String firstNonBlank(Map<String, String> map, String... keys) {
        for (String k : keys) {
            String v = map.get(k);
            if (v != null && !v.isBlank()) {
                return v.trim();
            }
        }
        return null;
    }

    private int parseIntSafe(String raw) {
        if (raw == null || raw.isBlank()) return 0;
        try {
            return (int) Math.round(Double.parseDouble(raw.replace(",", "").trim()));
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    private double parseDoubleSafe(String raw) {
        if (raw == null || raw.isBlank()) return 0.0;
        try {
            return Double.parseDouble(raw.replace(",", "").replace("$", "").trim());
        } catch (NumberFormatException e) {
            return 0.0;
        }
    }

    private String capitalize(String s) {
        if (s == null || s.isEmpty()) return s;
        return Character.toUpperCase(s.charAt(0)) + s.substring(1).toLowerCase(Locale.ROOT);
    }

    private record AggregatedProduct(
            String name,
            String sku,
            String category,
            int currentStock,
            int minStock,
            double price,
            String image,
            int prediction,
            int confidence,
            String trend,
            List<Integer> history,
            Map<String, Double> salesByMonth
    ) {}
}
