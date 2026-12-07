package com.inventiq.security;

import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.oauth2.core.OAuth2AuthenticationException;
import org.springframework.security.web.authentication.AuthenticationFailureHandler;
import org.springframework.stereotype.Component;

@Component
public class OAuth2AuthenticationFailureHandler implements AuthenticationFailureHandler {

    private final String frontendUrl;

    public OAuth2AuthenticationFailureHandler(
            @Value("${app.frontend-url:http://localhost:5173}") String frontendUrl) {
        this.frontendUrl = frontendUrl;
    }

    @Override
    public void onAuthenticationFailure(
            HttpServletRequest request,
            HttpServletResponse response,
            AuthenticationException exception) throws IOException, ServletException {
        String error = "oauth_failed";
        boolean consentDenied = "access_denied".equals(request.getParameter("error"))
                || exception instanceof OAuth2AuthenticationException oauthException
                        && "access_denied".equals(oauthException.getError().getErrorCode());
        if (consentDenied) {
            error = "oauth_cancelled";
        }

        String baseUrl = frontendUrl.replaceAll("/+$", "");
        response.sendRedirect(baseUrl + "/auth/oauth-callback?error=" + error);
    }
}
