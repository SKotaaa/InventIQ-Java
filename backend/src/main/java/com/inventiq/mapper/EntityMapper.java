package com.inventiq.mapper;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.inventiq.dto.ActivityDto;
import com.inventiq.dto.HistoricalPointDto;
import com.inventiq.dto.PredictionDto;
import com.inventiq.dto.ProductDto;
import com.inventiq.dto.SaleDto;
import com.inventiq.dto.StockHistoryDto;
import com.inventiq.dto.UserDto;
import com.inventiq.entity.Activity;
import com.inventiq.entity.Prediction;
import com.inventiq.entity.Product;
import com.inventiq.entity.Sale;
import com.inventiq.entity.StockHistory;
import com.inventiq.entity.User;
import java.util.Collections;
import java.util.List;
import org.springframework.stereotype.Component;

@Component
public class EntityMapper {

    private static final TypeReference<List<Integer>> INTEGER_LIST_TYPE = new TypeReference<>() {};
    private static final TypeReference<List<HistoricalPointDto>> HISTORICAL_LIST_TYPE = new TypeReference<>() {};

    private final ObjectMapper objectMapper;

    public EntityMapper(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    public UserDto toUserDto(User user) {
        return new UserDto(
                user.getId(),
                user.getName(),
                user.getEmail(),
                user.getRole(),
                user.getAvatar(),
                user.getAuthProvider(),
                user.isPasswordResetRequired(),
                user.getCreatedAt() != null ? user.getCreatedAt().toString() : null
        );
    }

    public ProductDto toProductDto(Product product) {
        return new ProductDto(
                product.getId(),
                product.getUser() != null ? product.getUser().getId() : null,
                product.getName(),
                product.getSku(),
                product.getCategory(),
                product.getCurrentStock(),
                product.getMinStock(),
                product.getPrice(),
                product.getStatus(),
                product.getPrediction(),
                product.getConfidence(),
                product.getTrend(),
                readHistoryList(product.getHistoryJson()),
                product.getLastUpdated() != null ? product.getLastUpdated().toString() : null,
                product.getImage(),
                product.getCreatedAt() != null ? product.getCreatedAt().toString() : null
        );
    }

    public ActivityDto toActivityDto(Activity activity) {
        return new ActivityDto(
                activity.getId(),
                activity.getUser() != null ? activity.getUser().getId() : null,
                activity.getType(),
                activity.getTitle(),
                activity.getDescription(),
                activity.getTimestamp() != null ? activity.getTimestamp().toString() : null,
                activity.getSeverity()
        );
    }

    public SaleDto toSaleDto(Sale sale) {
        return new SaleDto(
                sale.getId(),
                sale.getUser() != null ? sale.getUser().getId() : null,
                sale.getProduct() != null ? sale.getProduct().getId() : null,
                sale.getDate(),
                sale.getActual(),
                sale.getPredicted()
        );
    }

    public PredictionDto toPredictionDto(Prediction prediction) {
        return new PredictionDto(
                prediction.getId(),
                prediction.getUser() != null ? prediction.getUser().getId() : null,
                prediction.getProduct() != null ? prediction.getProduct().getId() : null,
                prediction.getProductName(),
                readHistoricalPoints(prediction.getHistoricalDataJson()),
                prediction.getPredictedValue(),
                prediction.getConfidence(),
                prediction.getSuggestedStock(),
                prediction.getTrend(),
                prediction.getDataSource(),
                prediction.getDataQuality(),
                prediction.isAiPowered(),
                prediction.getAiSummary(),
                prediction.getCreatedAt() != null ? prediction.getCreatedAt().toString() : null
        );
    }

    public StockHistoryDto toStockHistoryDto(StockHistory sh) {
        return new StockHistoryDto(
                sh.getId(),
                sh.getProduct() != null ? sh.getProduct().getId() : null,
                sh.getPreviousStock(),
                sh.getNewStock(),
                sh.getDelta(),
                sh.getReason(),
                sh.getRecordedAt() != null ? sh.getRecordedAt().toString() : null
        );
    }

    public String writeHistoryList(List<Integer> history) {
        if (history == null) {
            return null;
        }
        try {
            return objectMapper.writeValueAsString(history);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Failed to serialize product history", e);
        }
    }

    public List<Integer> readHistoryList(String historyJson) {
        if (historyJson == null || historyJson.isBlank()) {
            return Collections.emptyList();
        }
        try {
            return objectMapper.readValue(historyJson, INTEGER_LIST_TYPE);
        } catch (JsonProcessingException e) {
            return Collections.emptyList();
        }
    }

    public String writeHistoricalPoints(List<HistoricalPointDto> points) {
        if (points == null) {
            return "[]";
        }
        try {
            return objectMapper.writeValueAsString(points);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Failed to serialize prediction historical data", e);
        }
    }

    public List<HistoricalPointDto> readHistoricalPoints(String json) {
        if (json == null || json.isBlank()) {
            return Collections.emptyList();
        }
        try {
            return objectMapper.readValue(json, HISTORICAL_LIST_TYPE);
        } catch (JsonProcessingException e) {
            return Collections.emptyList();
        }
    }
}
