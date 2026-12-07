package com.inventiq.service;

import com.inventiq.dto.AnalyticsSummaryDto;
import com.inventiq.dto.HistoricalPointDto;
import com.inventiq.entity.Prediction;
import com.inventiq.entity.Product;
import com.inventiq.entity.Sale;
import com.inventiq.mapper.EntityMapper;
import com.inventiq.repository.ProductRepository;
import com.inventiq.repository.SaleRepository;
import com.inventiq.util.CsvCellSanitizer;
import com.inventiq.util.StockHealthCalculator;
import com.lowagie.text.Document;
import com.lowagie.text.Element;
import com.lowagie.text.Font;
import com.lowagie.text.FontFactory;
import com.lowagie.text.PageSize;
import com.lowagie.text.Paragraph;
import com.lowagie.text.Phrase;
import com.lowagie.text.pdf.PdfPCell;
import com.lowagie.text.pdf.PdfPTable;
import com.lowagie.text.pdf.PdfWriter;
import com.opencsv.CSVWriter;
import java.awt.Color;
import java.io.ByteArrayOutputStream;
import java.io.OutputStreamWriter;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ReportService {

    private static final Color BRAND_GREEN = new Color(5, 150, 105);
    private static final Color HEADER_TEXT = Color.WHITE;
    private static final Color ALT_ROW = new Color(245, 247, 250);
    private static final Font TITLE_FONT = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 18, Color.DARK_GRAY);
    private static final Font SUBTITLE_FONT = FontFactory.getFont(FontFactory.HELVETICA, 10, Color.GRAY);
    private static final Font HEADER_FONT = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 10, HEADER_TEXT);
    private static final Font BODY_FONT = FontFactory.getFont(FontFactory.HELVETICA, 9, Color.DARK_GRAY);

    private final ProductRepository productRepository;
    private final SaleRepository saleRepository;
    private final AnalyticsService analyticsService;
    private final PredictionService predictionService;
    private final EntityMapper mapper;

    public ReportService(
            ProductRepository productRepository,
            SaleRepository saleRepository,
            AnalyticsService analyticsService,
            PredictionService predictionService,
            EntityMapper mapper) {
        this.productRepository = productRepository;
        this.saleRepository = saleRepository;
        this.analyticsService = analyticsService;
        this.predictionService = predictionService;
        this.mapper = mapper;
    }

    @Transactional(readOnly = true)
    public byte[] generateInventoryPdf(String userId) {
        List<Product> products = productRepository.findAllByUser_IdOrderByCreatedAtDesc(userId);
        return buildProductTablePdf("InventIQ Inventory Report", "Complete inventory catalog and valuations", products);
    }

    @Transactional(readOnly = true)
    public byte[] generateStockStatusPdf(String userId) {
        List<Product> products = productRepository.findAllByUser_IdOrderByCreatedAtDesc(userId);
        return buildProductTablePdf("InventIQ Stock Status Report", "Stock health classification across all SKUs", products);
    }

    @Transactional(readOnly = true)
    public byte[] generateLowStockPdf(String userId) {
        List<Product> lowStock = productRepository.findAllByUser_IdOrderByCreatedAtDesc(userId).stream()
                .filter(p -> {
                    String h = StockHealthCalculator.getHealthStatus(p.getCurrentStock(), p.getMinStock());
                    return "Low Stock".equals(h) || "No Stock".equals(h);
                })
                .toList();
        return buildProductTablePdf("InventIQ Low-Stock Alert Report", "Products requiring immediate replenishment", lowStock);
    }

    @Transactional(readOnly = true)
    public byte[] generateSalesPdf(String userId) {
        List<Sale> sales = saleRepository.findAllByUser_IdOrderByCreatedAtAsc(userId);
        try (ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Document doc = new Document(PageSize.A4);
            PdfWriter.getInstance(doc, out);
            doc.open();

            addTitleBlock(doc, "InventIQ Sales Performance Report", "Actual vs predicted sales history");
            if (sales.isEmpty()) {
                doc.add(new Paragraph("No sales records available.", BODY_FONT));
            } else {
                PdfPTable table = new PdfPTable(3);
                table.setWidthPercentage(100);
                addHeaders(table, "Period / Date", "Actual Sales", "Predicted Sales");
                boolean alt = false;
                for (Sale s : sales) {
                    addRow(table, alt, s.getDate(), s.getActual().toPlainString(), s.getPredicted().toPlainString());
                    alt = !alt;
                }
                doc.add(table);
            }
            doc.close();
            return out.toByteArray();
        } catch (Exception e) {
            throw new IllegalStateException("Failed to generate sales PDF", e);
        }
    }

    @Transactional(readOnly = true)
    public byte[] generateAnalyticsSummaryPdf(String userId) {
        AnalyticsSummaryDto summary = analyticsService.getSummary(userId);
        List<Product> products = productRepository.findAllByUser_IdOrderByCreatedAtDesc(userId);

        try (ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Document doc = new Document(PageSize.A4);
            PdfWriter.getInstance(doc, out);
            doc.open();

            addTitleBlock(doc, "InventIQ Inventory Analytics Report", "Executive summary and product performance");
            doc.add(new Paragraph(
                    "Total Products: %d   |   Total Units: %d   |   Total Value: $%s   |   Optimization Score: %d/100"
                            .formatted(summary.totalProducts(), summary.totalStockUnits(),
                                    summary.totalInventoryValue().toPlainString(), summary.optimizationScore()),
                    BODY_FONT
            ));
            doc.add(new Paragraph(
                    "In Stock: %d   |   Low Stock: %d   |   Excess Stock: %d   |   Out of Stock: %d"
                            .formatted(summary.inStockCount(), summary.lowStockCount(),
                                    summary.excessStockCount(), summary.outOfStockCount()),
                    BODY_FONT
            ));
            doc.add(new Paragraph(" "));

            if (products.isEmpty()) {
                doc.add(new Paragraph("No inventory products available.", BODY_FONT));
            } else {
                PdfPTable table = new PdfPTable(6);
                table.setWidthPercentage(100);
                addHeaders(table, "Name", "SKU", "Category", "Stock", "Price ($)", "Status");
                boolean alt = false;
                for (Product p : products) {
                    addRow(table, alt,
                            p.getName(),
                            p.getSku(),
                            p.getCategory(),
                            String.valueOf(p.getCurrentStock()),
                            p.getPrice() != null ? p.getPrice().toPlainString() : "0.00",
                            StockHealthCalculator.getHealthStatus(p.getCurrentStock(), p.getMinStock()));
                    alt = !alt;
                }
                doc.add(table);
            }
            doc.close();
            return out.toByteArray();
        } catch (Exception e) {
            throw new IllegalStateException("Failed to generate analytics PDF", e);
        }
    }

    @Transactional(readOnly = true)
    public byte[] generatePredictionPdf(String userId, String predictionId) {
        Prediction pred = predictionService.getOwnedPrediction(userId, predictionId);
        List<HistoricalPointDto> points = mapper.readHistoricalPoints(pred.getHistoricalDataJson());

        try (ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Document doc = new Document(PageSize.A4);
            PdfWriter.getInstance(doc, out);
            doc.open();

            addTitleBlock(doc, "Demand Forecast Report", "Product: " + pred.getProductName());
            doc.add(new Paragraph(
                    "Predicted Demand: %d units   |   Suggested Stock: %d units   |   Confidence: %d%%   |   Trend: %s"
                            .formatted(pred.getPredictedValue(), pred.getSuggestedStock(), pred.getConfidence(), pred.getTrend()),
                    BODY_FONT
            ));
            doc.add(new Paragraph(" "));

            PdfPTable table = new PdfPTable(2);
            table.setWidthPercentage(100);
            addHeaders(table, "Month", "Demand (Units)");
            boolean alt = false;
            for (HistoricalPointDto pt : points) {
                addRow(table, alt, pt.month(), pt.value() != null ? String.valueOf(pt.value()) : "N/A");
                alt = !alt;
            }
            addRow(table, alt, "Next Period (Predicted)", String.valueOf(pred.getPredictedValue()));
            doc.add(table);
            doc.close();
            return out.toByteArray();
        } catch (Exception e) {
            throw new IllegalStateException("Failed to generate prediction PDF", e);
        }
    }

    @Transactional(readOnly = true)
    public byte[] generatePredictionCsv(String userId, String predictionId) {
        Prediction pred = predictionService.getOwnedPrediction(userId, predictionId);
        List<HistoricalPointDto> points = mapper.readHistoricalPoints(pred.getHistoricalDataJson());

        try (ByteArrayOutputStream out = new ByteArrayOutputStream();
             OutputStreamWriter osw = new OutputStreamWriter(out, StandardCharsets.UTF_8);
             CSVWriter writer = new CSVWriter(osw)) {
            writer.writeNext(new String[]{"Month", "Actual Demand", "Predicted Demand"});
            for (HistoricalPointDto pt : points) {
                writer.writeNext(new String[]{
                        CsvCellSanitizer.protectFormula(pt.month()),
                        pt.value() != null ? String.valueOf(pt.value()) : "",
                        ""
                });
            }
            writer.writeNext(new String[]{"Next Period", "0", String.valueOf(pred.getPredictedValue())});
            writer.flush();
            return out.toByteArray();
        } catch (Exception e) {
            throw new IllegalStateException("Failed to generate prediction CSV", e);
        }
    }

    private byte[] buildProductTablePdf(String title, String subtitle, List<Product> products) {
        try (ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Document doc = new Document(PageSize.A4);
            PdfWriter.getInstance(doc, out);
            doc.open();

            addTitleBlock(doc, title, subtitle);
            if (products.isEmpty()) {
                doc.add(new Paragraph("No matching inventory records found.", BODY_FONT));
            } else {
                PdfPTable table = new PdfPTable(7);
                table.setWidthPercentage(100);
                addHeaders(table, "Name", "SKU", "Category", "Stock", "Min Stock", "Price ($)", "Status");
                boolean alt = false;
                BigDecimal totalValue = BigDecimal.ZERO;
                for (Product p : products) {
                    int min = StockHealthCalculator.resolveSafeMinStock(p.getMinStock(), p.getCurrentStock());
                    BigDecimal price = p.getPrice() != null ? p.getPrice() : BigDecimal.ZERO;
                    totalValue = totalValue.add(price.multiply(BigDecimal.valueOf(p.getCurrentStock())));
                    addRow(table, alt,
                            p.getName(),
                            p.getSku(),
                            p.getCategory(),
                            String.valueOf(p.getCurrentStock()),
                            String.valueOf(min),
                            price.toPlainString(),
                            StockHealthCalculator.getHealthStatus(p.getCurrentStock(), p.getMinStock()));
                    alt = !alt;
                }
                doc.add(table);
                doc.add(new Paragraph(" "));
                doc.add(new Paragraph("Total Items: " + products.size() + "   |   Total Value: $" + totalValue.toPlainString(), BODY_FONT));
            }
            doc.close();
            return out.toByteArray();
        } catch (Exception e) {
            throw new IllegalStateException("Failed to generate PDF report", e);
        }
    }

    private void addTitleBlock(Document doc, String title, String subtitle) throws Exception {
        doc.add(new Paragraph(title, TITLE_FONT));
        String timestamp = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm"));
        doc.add(new Paragraph(subtitle + " • Generated: " + timestamp, SUBTITLE_FONT));
        doc.add(new Paragraph(" "));
    }

    private void addHeaders(PdfPTable table, String... headers) {
        for (String h : headers) {
            PdfPCell cell = new PdfPCell(new Phrase(h, HEADER_FONT));
            cell.setBackgroundColor(BRAND_GREEN);
            cell.setPadding(6);
            cell.setHorizontalAlignment(Element.ALIGN_LEFT);
            table.addCell(cell);
        }
    }

    private void addRow(PdfPTable table, boolean alt, String... values) {
        for (String v : values) {
            PdfPCell cell = new PdfPCell(new Phrase(v != null ? v : "", BODY_FONT));
            if (alt) {
                cell.setBackgroundColor(ALT_ROW);
            }
            cell.setPadding(5);
            table.addCell(cell);
        }
    }
}
