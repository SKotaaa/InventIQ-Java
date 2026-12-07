package com.inventiq.controller;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.inventiq.dto.ProductRequest;
import com.inventiq.dto.SignupRequest;
import com.inventiq.dto.StockUpdateRequest;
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
class ProductAndAuthorizationIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    private String signupAndGetToken(String prefix) throws Exception {
        String email = prefix + "-" + System.nanoTime() + "@inventiq.test";
        MvcResult res = mockMvc.perform(post("/api/auth/signup")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new SignupRequest("User " + prefix, email, "Password123!"))))
                .andExpect(status().isCreated())
                .andReturn();
        return objectMapper.readTree(res.getResponse().getContentAsString()).get("token").asText();
    }

    @Test
    void productCrudStockHistoryCsvImportAndUserIsolation() throws Exception {
        String tokenA = signupAndGetToken("owner");
        String tokenB = signupAndGetToken("other");

        // Unauthenticated requests blocked
        mockMvc.perform(get("/api/products"))
                .andExpect(status().isUnauthorized());

        // Create product
        ProductRequest createReq = new ProductRequest(
                "Wireless Headphones", "WH-100", "Audio", 120, 100, BigDecimal.valueOf(199.99),
                140, 88, "High", List.of(80, 95, 110, 120), ""
        );

        MvcResult createdRes = mockMvc.perform(post("/api/products")
                        .header("Authorization", "Bearer " + tokenA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(createReq)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("In Stock"))
                .andReturn();

        String productId = objectMapper.readTree(createdRes.getResponse().getContentAsString()).get("id").asText();

        // User B cannot access or delete User A's product
        mockMvc.perform(get("/api/products/" + productId)
                        .header("Authorization", "Bearer " + tokenB))
                .andExpect(status().isNotFound());

        // Update stock to Low Stock and check history
        mockMvc.perform(patch("/api/products/" + productId + "/stock")
                        .header("Authorization", "Bearer " + tokenA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new StockUpdateRequest(40, 100, "Retail fulfillment"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("Low Stock"));

        mockMvc.perform(get("/api/products/" + productId + "/history")
                        .header("Authorization", "Bearer " + tokenA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2));

        // Update product
        ProductRequest updateReq = new ProductRequest(
                "Wireless Headphones Pro", "WH-100", "Audio", 200, 100, BigDecimal.valueOf(219.99),
                210, 90, "Stable", List.of(80, 95, 110, 200), ""
        );
        mockMvc.perform(put("/api/products/" + productId)
                        .header("Authorization", "Bearer " + tokenA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(updateReq)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("Excess Stock"));

        // CSV Import with duplicate SKU detection
        String csv = """
                Product,SKU,Category,Jan,Feb,Mar,Price,MinStock
                Apple Juice,SKU-CSV-1,Beverages,1500,1600,1800,12.99,100
                Duplicate Juice,SKU-CSV-1,Beverages,500,600,700,10.00,50
                """;
        MockMultipartFile csvFile = new MockMultipartFile(
                "file", "sample.csv", "text/csv", csv.getBytes(StandardCharsets.UTF_8));

        mockMvc.perform(multipart("/api/products/import")
                        .file(csvFile)
                        .header("Authorization", "Bearer " + tokenA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.importedCount").value(1))
                .andExpect(jsonPath("$.duplicateSkuCount").value(1));

        // Export CSV & Excel & PDF
        mockMvc.perform(get("/api/products/export/csv").header("Authorization", "Bearer " + tokenA))
                .andExpect(status().isOk())
                .andExpect(header().string("Content-Disposition", "attachment; filename=inventory-list.csv"));

        mockMvc.perform(get("/api/products/export/excel").header("Authorization", "Bearer " + tokenA))
                .andExpect(status().isOk())
                .andExpect(header().string("Content-Disposition", "attachment; filename=inventory-list.xlsx"));

        mockMvc.perform(get("/api/reports/inventory/pdf").header("Authorization", "Bearer " + tokenA))
                .andExpect(status().isOk())
                .andExpect(header().string("Content-Disposition", "attachment; filename=inventory-report.pdf"));

        // Delete product
        mockMvc.perform(delete("/api/products/" + productId)
                        .header("Authorization", "Bearer " + tokenA))
                .andExpect(status().isOk());

        // Non-admin user cannot access admin endpoint
        mockMvc.perform(get("/api/users")
                        .header("Authorization", "Bearer " + tokenA))
                .andExpect(status().isForbidden());
    }

    @Test
    void imageUploadRequiresAuthenticationAndValidImageSignature() throws Exception {
        MockMultipartFile validPng = new MockMultipartFile(
                "file",
                "product.png",
                "image/png",
                new byte[] {(byte) 0x89, 0x50, 0x4e, 0x47, 0x0d, 0x0a, 0x1a, 0x0a}
        );
        mockMvc.perform(multipart("/api/files/upload").file(validPng))
                .andExpect(status().isUnauthorized());

        String ownerToken = signupAndGetToken("image-upload");
        String otherToken = signupAndGetToken("image-reader");
        MvcResult uploadResult = mockMvc.perform(multipart("/api/files/upload")
                        .file(validPng)
                        .header("Authorization", "Bearer " + ownerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.url").isNotEmpty())
                .andReturn();
        String imageUrl = objectMapper.readTree(uploadResult.getResponse().getContentAsString())
                .get("url").asText();

        MockMultipartFile spoofedPng = new MockMultipartFile(
                "file", "product.png", "image/png", "not an image".getBytes(StandardCharsets.UTF_8));
        mockMvc.perform(multipart("/api/files/upload")
                        .file(spoofedPng)
                        .header("Authorization", "Bearer " + ownerToken))
                .andExpect(status().isBadRequest());

        mockMvc.perform(get(imageUrl))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get(imageUrl)
                        .header("Authorization", "Bearer " + otherToken))
                .andExpect(status().isNotFound());
        mockMvc.perform(get(imageUrl)
                        .header("Authorization", "Bearer " + ownerToken))
                .andExpect(status().isOk())
                .andExpect(header().string("X-Content-Type-Options", "nosniff"));
    }
}
