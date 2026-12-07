package com.inventiq.controller;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.inventiq.dto.ActivityRequest;
import com.inventiq.dto.DemandPredictionRequest;
import com.inventiq.dto.ProductRequest;
import com.inventiq.dto.SaleRequest;
import com.inventiq.dto.SignupRequest;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class AnalyticsSalesActivityPredictionIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Test
    void analyticsUsesPersistedStockAndIncludesZeroStockProducts() throws Exception {
        String email = "zero-stock-" + System.nanoTime() + "@inventiq.test";
        MvcResult authRes = mockMvc.perform(post("/api/auth/signup")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new SignupRequest("Analyst", email, "Pass1234!"))))
                .andExpect(status().isCreated())
                .andReturn();
        String token = objectMapper.readTree(authRes.getResponse().getContentAsString()).get("token").asText();

        ProductRequest product = new ProductRequest(
                "Out of Stock Product", "ZERO-1", "Test", 0, 10, BigDecimal.valueOf(5),
                0, 0, "Stable", List.of(100, 150), ""
        );
        mockMvc.perform(post("/api/products")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(product)))
                .andExpect(status().isCreated());

        mockMvc.perform(get("/api/analytics/summary").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalStockUnits").value(0))
                .andExpect(jsonPath("$.outOfStockCount").value(1))
                .andExpect(jsonPath("$.productPerformance[0].currentStock").value(0))
                .andExpect(jsonPath("$.productPerformance[0].status").value("No Stock"));
    }

    @Test
    void analyticsSalesActivitiesAndPredictionsEndToEnd() throws Exception {
        String email = "analytics-" + System.nanoTime() + "@inventiq.test";
        MvcResult authRes = mockMvc.perform(post("/api/auth/signup")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new SignupRequest("Analyst", email, "Pass1234!"))))
                .andExpect(status().isCreated())
                .andReturn();
        String token = objectMapper.readTree(authRes.getResponse().getContentAsString()).get("token").asText();

        // Add product
        ProductRequest prodReq = new ProductRequest(
                "Orange Juice", "OJ-1", "Beverages", 150, 100, BigDecimal.valueOf(14.50),
                160, 85, "High", List.of(100, 120, 150), ""
        );
        mockMvc.perform(post("/api/products")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(prodReq)))
                .andExpect(status().isCreated());

        // Create Sale
        mockMvc.perform(post("/api/sales")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new SaleRequest(null, "Mar", BigDecimal.valueOf(1500), BigDecimal.valueOf(1580)))))
                .andExpect(status().isCreated());

        mockMvc.perform(get("/api/sales").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1));

        // Analytics summary uses real DB records
        mockMvc.perform(get("/api/analytics/summary").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalProducts").value(1))
                .andExpect(jsonPath("$.totalStockUnits").value(150))
                .andExpect(jsonPath("$.inStockCount").value(1));

        // Activity create & delete
        MvcResult actRes = mockMvc.perform(post("/api/activities")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new ActivityRequest("forecast_update", "Test Log", "Verified activity API", "info"))))
                .andExpect(status().isCreated())
                .andReturn();
        String actId = objectMapper.readTree(actRes.getResponse().getContentAsString()).get("id").asText();

        mockMvc.perform(get("/api/activities").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk());

        mockMvc.perform(delete("/api/activities/" + actId).header("Authorization", "Bearer " + token))
                .andExpect(status().isOk());

        // Upload Prediction CSV & export prediction PDF
        String csv = """
                Product,Jan,Feb,Mar,Apr
                Solar Battery,100,120,140,160
                """;
        MockMultipartFile file = new MockMultipartFile("file", "forecast.csv", "text/csv", csv.getBytes(StandardCharsets.UTF_8));
        MvcResult predRes = mockMvc.perform(multipart("/api/predictions/upload")
                        .file(file)
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].productName").value("Solar Battery"))
                .andReturn();

        String predId = objectMapper.readTree(predRes.getResponse().getContentAsString()).get(0).get("id").asText();

        mockMvc.perform(get("/api/reports/predictions/" + predId + "/pdf")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/reports/analytics/pdf")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk());

        // Demand prediction endpoint returns honest fallback in test profile (no GEMINI_API_KEY)
        mockMvc.perform(post("/api/predictions/generate")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new DemandPredictionRequest(null, "Solar Battery", "Energy", 160, 100, List.of(100, 120, 140, 160), null))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.aiPowered").value(false))
                .andExpect(jsonPath("$.source").value("local-fallback"));
    }
}
