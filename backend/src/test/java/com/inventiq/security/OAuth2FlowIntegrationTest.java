package com.inventiq.security;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.net.URI;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.web.util.UriComponentsBuilder;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@TestPropertySource(properties = {
        "spring.security.oauth2.client.registration.google.client-id=oauth-test-client",
        "spring.security.oauth2.client.registration.google.client-secret=oauth-test-secret",
        "spring.security.oauth2.client.registration.google.redirect-uri=http://localhost:8080/login/oauth2/code/google",
        "app.frontend-url=http://localhost:5173"
})
class OAuth2FlowIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Test
    void authorizationRequestUsesOidcScopeConfiguredCallbackAndState() throws Exception {
        MvcResult result = mockMvc.perform(get("/oauth2/authorization/google"))
                .andExpect(status().is3xxRedirection())
                .andReturn();

        URI authorizationUri = URI.create(result.getResponse().getRedirectedUrl());
        var parameters = UriComponentsBuilder.fromUri(authorizationUri).build().getQueryParams();
        assertTrue(parameters.getFirst("scope").contains("openid"));
        assertTrue(parameters.getFirst("scope").contains("email"));
        assertTrue(parameters.getFirst("scope").contains("profile"));
        assertTrue(parameters.getFirst("redirect_uri").equals(
                "http://localhost:8080/login/oauth2/code/google"));
        assertNotNull(parameters.getFirst("state"));
        assertNotNull(result.getRequest().getSession(false));
    }

    @Test
    void callbackRejectsMismatchedStateAndRedirectsToFrontendFailureRoute() throws Exception {
        MvcResult initiation = mockMvc.perform(get("/oauth2/authorization/google"))
                .andExpect(status().is3xxRedirection())
                .andReturn();
        MockHttpSession session = (MockHttpSession) initiation.getRequest().getSession(false);
        assertNotNull(session);

        mockMvc.perform(get("/login/oauth2/code/google")
                        .session(session)
                        .param("code", "unused-authorization-code")
                        .param("state", "incorrect-state"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl(
                        "http://localhost:5173/auth/oauth-callback?error=oauth_failed"));
    }

    @Test
    void callbackHandlesGoogleConsentCancellation() throws Exception {
        MvcResult initiation = mockMvc.perform(get("/oauth2/authorization/google"))
                .andExpect(status().is3xxRedirection())
                .andReturn();
        MockHttpSession session = (MockHttpSession) initiation.getRequest().getSession(false);
        assertNotNull(session);

        String state = UriComponentsBuilder.fromUriString(initiation.getResponse().getRedirectedUrl())
                .build().getQueryParams().getFirst("state");
        assertNotNull(state);

        mockMvc.perform(get("/login/oauth2/code/google")
                        .session(session)
                        .param("error", "access_denied")
                        .param("state", state))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl(
                        "http://localhost:5173/auth/oauth-callback?error=oauth_cancelled"));
    }
}
