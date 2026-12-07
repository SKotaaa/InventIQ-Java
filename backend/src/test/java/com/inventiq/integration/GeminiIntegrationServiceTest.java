package com.inventiq.integration;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withServerError;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.inventiq.dto.AiInsightResponse;
import com.inventiq.dto.DemandPredictionRequest;
import com.inventiq.dto.DemandPredictionResponse;
import com.inventiq.entity.Product;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.http.HttpMethod;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

@ExtendWith(OutputCaptureExtension.class)
class GeminiIntegrationServiceTest {

    @Test
    void returnsHonestLocalFallbackWhenApiKeyMissing() {
        RateLimiterService limiter = new RateLimiterService(20);
        GeminiIntegrationService service = new GeminiIntegrationService(
                RestClient.builder().build(),
                new ObjectMapper(),
                limiter,
                "",
                "gemini-3.8-flash"
        );

        assertFalse(service.isConfigured());
        DemandPredictionResponse resp = service.predictDemand(
                "user-1",
                new DemandPredictionRequest(null, "Apple Juice", "Beverages", 100, 50, List.of(100, 120, 140), null)
        );

        assertFalse(resp.aiPowered());
        assertEquals("local-fallback", resp.source());
        assertNotNull(resp.warning());
        assertTrue(resp.predictedDemand() > 0);
    }

    @Test
    void doesNotExposeApiKeyWhenGeminiRequestFails(CapturedOutput output) {
        String apiKey = "synthetic-api-secret";
        String uri = "https://generativelanguage.googleapis.com/v1beta/models/gemini-3.8-flash:generateContent";
        RestClient.Builder builder = RestClient.builder()
                .baseUrl("https://generativelanguage.googleapis.com");
        MockRestServiceServer mockServer = MockRestServiceServer.bindTo(builder).build();
        mockServer.expect(requestTo(uri))
                .andExpect(method(HttpMethod.POST))
                .andExpect(org.springframework.test.web.client.match.MockRestRequestMatchers.header(
                        "x-goog-api-key", apiKey))
                .andRespond(withServerError());

        GeminiIntegrationService service = new GeminiIntegrationService(
                builder.build(),
                new ObjectMapper(),
                new RateLimiterService(20),
                apiKey,
                "gemini-3.8-flash"
        );

        DemandPredictionResponse response = service.predictDemand(
                "user-1",
                new DemandPredictionRequest(null, "Synthetic Product", "Testing", 10, 2, List.of(5, 8), null)
        );

        assertFalse(response.aiPowered());
        assertEquals("local-fallback", response.source());
        assertFalse(response.warning().contains(apiKey));
        assertFalse(response.warning().contains(uri));
        assertFalse(output.getAll().contains(apiKey));
        assertFalse(output.getAll().contains(uri));
        mockServer.verify();
    }

    @Test
    void doesNotExposeApiKeyWhenGeminiInsightsRequestFails(CapturedOutput output) {
        String apiKey = "synthetic-api-secret";
        String uri = "https://generativelanguage.googleapis.com/v1beta/models/gemini-3.8-flash:generateContent";
        RestClient.Builder builder = RestClient.builder()
                .baseUrl("https://generativelanguage.googleapis.com");
        MockRestServiceServer mockServer = MockRestServiceServer.bindTo(builder).build();
        mockServer.expect(requestTo(uri))
                .andExpect(method(HttpMethod.POST))
                .andExpect(org.springframework.test.web.client.match.MockRestRequestMatchers.header(
                        "x-goog-api-key", apiKey))
                .andRespond(withServerError());

        GeminiIntegrationService service = new GeminiIntegrationService(
                builder.build(),
                new ObjectMapper(),
                new RateLimiterService(20),
                apiKey,
                "gemini-3.8-flash"
        );
        Product product = new Product();
        product.setName("Synthetic Product");
        product.setCategory("Testing");
        product.setCurrentStock(10);
        product.setMinStock(2);

        AiInsightResponse response = service.generateInventoryInsights("user-1", List.of(product));

        assertFalse(response.aiPowered());
        assertEquals("local-fallback", response.source());
        assertFalse(response.warning().contains(apiKey));
        assertFalse(response.warning().contains(uri));
        assertFalse(output.getAll().contains(apiKey));
        assertFalse(output.getAll().contains(uri));
        mockServer.verify();
    }
}
