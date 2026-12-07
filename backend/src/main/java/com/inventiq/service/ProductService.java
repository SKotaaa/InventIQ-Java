package com.inventiq.service;

import com.inventiq.dto.DemandPredictionRequest;
import com.inventiq.dto.DemandPredictionResponse;
import com.inventiq.dto.ProductDto;
import com.inventiq.dto.ProductRequest;
import com.inventiq.dto.StockHistoryDto;
import com.inventiq.dto.StockUpdateRequest;
import com.inventiq.entity.Product;
import com.inventiq.entity.StockHistory;
import com.inventiq.entity.User;
import com.inventiq.exception.DuplicateResourceException;
import com.inventiq.exception.ResourceNotFoundException;
import com.inventiq.integration.GeminiIntegrationService;
import com.inventiq.mapper.EntityMapper;
import com.inventiq.repository.ProductRepository;
import com.inventiq.repository.StockHistoryRepository;
import com.inventiq.repository.UserRepository;
import com.inventiq.util.StockHealthCalculator;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ProductService {

    private static final Set<String> ALLOWED_SORT_FIELDS = Set.of(
            "name", "sku", "category", "currentStock", "minStock", "price", "status", "prediction", "confidence", "createdAt", "lastUpdated"
    );

    private final ProductRepository productRepository;
    private final UserRepository userRepository;
    private final StockHistoryRepository stockHistoryRepository;
    private final ActivityService activityService;
    private final GeminiIntegrationService geminiIntegrationService;
    private final EntityMapper mapper;

    public ProductService(
            ProductRepository productRepository,
            UserRepository userRepository,
            StockHistoryRepository stockHistoryRepository,
            ActivityService activityService,
            GeminiIntegrationService geminiIntegrationService,
            EntityMapper mapper) {
        this.productRepository = productRepository;
        this.userRepository = userRepository;
        this.stockHistoryRepository = stockHistoryRepository;
        this.activityService = activityService;
        this.geminiIntegrationService = geminiIntegrationService;
        this.mapper = mapper;
    }

    @Transactional(readOnly = true)
    public List<ProductDto> getProducts(String userId, String search, String category, String status, String sortBy, String sortDir) {
        String field = (sortBy != null && ALLOWED_SORT_FIELDS.contains(sortBy)) ? sortBy : "createdAt";
        Sort.Direction direction = "asc".equalsIgnoreCase(sortDir) ? Sort.Direction.ASC : Sort.Direction.DESC;
        Sort sort = Sort.by(direction, field);

        List<Product> products = productRepository.searchProducts(userId, search, category, status, sort);
        return products.stream().map(mapper::toProductDto).toList();
    }

    @Transactional(readOnly = true)
    public ProductDto getProduct(String userId, String id) {
        Product product = findOwnedProduct(userId, id);
        return mapper.toProductDto(product);
    }

    @Transactional
    public ProductDto createProduct(String userId, ProductRequest request) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));

        String sku = (request.sku() == null || request.sku().isBlank())
                ? "SKU-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase()
                : request.sku().trim();

        if (productRepository.existsByUser_IdAndSkuIgnoreCase(userId, sku)) {
            throw new DuplicateResourceException("A product with SKU '" + sku + "' already exists");
        }

        int currentStock = request.currentStock() != null ? request.currentStock() : 0;
        int minStock = request.minStock() != null ? request.minStock() : 0;

        Integer prediction = request.prediction();
        Integer confidence = request.confidence();
        if (prediction == null || confidence == null) {
            DemandPredictionResponse aiPred = geminiIntegrationService.predictDemand(
                    userId,
                    new DemandPredictionRequest(null, request.name(), request.category(), currentStock, minStock, request.history(), null)
            );
            prediction = prediction != null ? prediction : aiPred.predictedDemand();
            confidence = confidence != null ? confidence : aiPred.confidence();
        }

        String status = StockHealthCalculator.getHealthStatus(currentStock, minStock);
        String trend = StockHealthCalculator.determineTrend(prediction, currentStock, request.trend());

        Product product = new Product();
        product.setUser(user);
        product.setName(request.name().trim());
        product.setSku(sku);
        product.setCategory(request.category().trim());
        product.setCurrentStock(currentStock);
        product.setMinStock(minStock);
        product.setPrice(request.price() != null ? request.price() : BigDecimal.ZERO);
        product.setStatus(status);
        product.setPrediction(prediction);
        product.setConfidence(confidence);
        product.setTrend(trend);
        product.setHistoryJson(mapper.writeHistoryList(request.history()));
        product.setImage(request.image() != null ? request.image().trim() : "");
        product.setLastUpdated(Instant.now());

        Product saved = productRepository.save(product);
        recordStockHistory(user, saved, 0, currentStock, "Initial product creation");
        activityService.log(user, "inventory_change", "Product Added", "Added " + saved.getName() + " to inventory.", "success");

        if ("Low Stock".equals(status) || "No Stock".equals(status)) {
            activityService.log(user, "stock_alert", status + " Alert",
                    saved.getName() + " is currently at " + currentStock + " units.", "warning");
        }

        return mapper.toProductDto(saved);
    }

    @Transactional
    public ProductDto updateProduct(String userId, String id, ProductRequest request) {
        Product product = findOwnedProduct(userId, id);
        User user = product.getUser();

        String sku = (request.sku() == null || request.sku().isBlank())
                ? product.getSku()
                : request.sku().trim();

        if (productRepository.existsByUser_IdAndSkuIgnoreCaseAndIdNot(userId, sku, id)) {
            throw new DuplicateResourceException("Another product already uses SKU '" + sku + "'");
        }

        int previousStock = product.getCurrentStock();
        int newStock = request.currentStock() != null ? request.currentStock() : previousStock;
        int minStock = request.minStock() != null ? request.minStock() : product.getMinStock();

        int prediction = request.prediction() != null ? request.prediction() : product.getPrediction();
        int confidence = request.confidence() != null ? request.confidence() : product.getConfidence();
        String status = StockHealthCalculator.getHealthStatus(newStock, minStock);
        String trend = StockHealthCalculator.determineTrend(prediction, newStock, request.trend() != null ? request.trend() : product.getTrend());

        product.setName(request.name().trim());
        product.setSku(sku);
        product.setCategory(request.category().trim());
        product.setCurrentStock(newStock);
        product.setMinStock(minStock);
        product.setPrice(request.price() != null ? request.price() : product.getPrice());
        product.setStatus(status);
        product.setPrediction(prediction);
        product.setConfidence(confidence);
        product.setTrend(trend);
        if (request.history() != null) {
            product.setHistoryJson(mapper.writeHistoryList(request.history()));
        }
        if (request.image() != null) {
            product.setImage(request.image().trim());
        }
        product.setLastUpdated(Instant.now());

        Product saved = productRepository.save(product);
        if (previousStock != newStock) {
            recordStockHistory(user, saved, previousStock, newStock, "Product edit");
        }
        activityService.log(user, "inventory_change", "Product Updated", "Updated " + saved.getName() + " details.", "info");
        return mapper.toProductDto(saved);
    }

    @Transactional
    public ProductDto updateStock(String userId, String id, StockUpdateRequest request) {
        Product product = findOwnedProduct(userId, id);
        User user = product.getUser();

        int previousStock = product.getCurrentStock();
        int newStock = request.currentStock();
        int minStock = request.minStock() != null ? request.minStock() : product.getMinStock();

        String status = StockHealthCalculator.getHealthStatus(newStock, minStock);
        String trend = StockHealthCalculator.determineTrend(product.getPrediction(), newStock, product.getTrend());

        product.setCurrentStock(newStock);
        product.setMinStock(minStock);
        product.setStatus(status);
        product.setTrend(trend);
        product.setLastUpdated(Instant.now());

        Product saved = productRepository.save(product);
        String reason = (request.reason() != null && !request.reason().isBlank()) ? request.reason().trim() : "Manual stock adjustment";
        recordStockHistory(user, saved, previousStock, newStock, reason);

        if ("Low Stock".equals(status) || "No Stock".equals(status)) {
            activityService.log(user, "stock_alert", status + " Alert",
                    saved.getName() + " stock adjusted to " + newStock + " units.", "warning");
        } else {
            activityService.log(user, "inventory_change", "Stock Adjusted",
                    saved.getName() + " stock changed from " + previousStock + " to " + newStock + ".", "info");
        }

        return mapper.toProductDto(saved);
    }

    @Transactional
    public void deleteProduct(String userId, String id) {
        Product product = findOwnedProduct(userId, id);
        String name = product.getName();
        User user = product.getUser();
        productRepository.delete(product);
        activityService.log(user, "inventory_change", "Product Deleted", "Removed " + name + " from inventory.", "warning");
    }

    @Transactional
    public void bulkDelete(String userId, List<String> ids) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));
        productRepository.deleteAllByIdInAndUser_Id(ids, userId);
        activityService.log(user, "inventory_change", "Bulk Deletion",
                "Removed " + ids.size() + " items from inventory.", "warning");
    }

    @Transactional(readOnly = true)
    public List<StockHistoryDto> getStockHistory(String userId, String productId) {
        findOwnedProduct(userId, productId);
        return stockHistoryRepository.findAllByProduct_IdAndUser_IdOrderByRecordedAtDesc(productId, userId)
                .stream()
                .map(mapper::toStockHistoryDto)
                .toList();
    }

    public Product findOwnedProduct(String userId, String productId) {
        return productRepository.findByIdAndUser_Id(productId, userId)
                .orElseThrow(() -> new ResourceNotFoundException("Product not found"));
    }

    public void recordStockHistory(User user, Product product, int previousStock, int newStock, String reason) {
        StockHistory entry = new StockHistory();
        entry.setUser(user);
        entry.setProduct(product);
        entry.setPreviousStock(previousStock);
        entry.setNewStock(newStock);
        entry.setDelta(newStock - previousStock);
        entry.setReason(reason);
        stockHistoryRepository.save(entry);
    }
}
