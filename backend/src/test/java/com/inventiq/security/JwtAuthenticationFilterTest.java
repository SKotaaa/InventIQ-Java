package com.inventiq.security;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import io.jsonwebtoken.Claims;
import jakarta.servlet.FilterChain;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

class JwtAuthenticationFilterTest {

    @Test
    void propagatesDatabaseFailureInsteadOfTreatingValidTokenAsInvalid() throws Exception {
        JwtTokenProvider tokenProvider = mock(JwtTokenProvider.class);
        CustomUserDetailsService userDetailsService = mock(CustomUserDetailsService.class);
        TokenBlacklistService tokenBlacklistService = mock(TokenBlacklistService.class);
        Claims claims = mock(Claims.class);
        when(tokenProvider.parseClaims("valid-token")).thenReturn(claims);
        when(claims.getId()).thenReturn("token-id");
        when(tokenBlacklistService.isRevoked("token-id"))
                .thenThrow(new DataAccessResourceFailureException("database unavailable"));
        JwtAuthenticationFilter filter = new JwtAuthenticationFilter(
                tokenProvider, userDetailsService, tokenBlacklistService);
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.addHeader("Authorization", "Bearer valid-token");
        MockHttpServletResponse response = new MockHttpServletResponse();
        FilterChain chain = (servletRequest, servletResponse) -> {};

        assertThrows(DataAccessResourceFailureException.class,
                () -> filter.doFilter(request, response, chain));
        verifyNoInteractions(userDetailsService);
    }
}
