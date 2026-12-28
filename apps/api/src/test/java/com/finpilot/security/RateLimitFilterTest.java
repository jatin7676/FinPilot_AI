package com.finpilot.security;

import jakarta.servlet.FilterChain;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;

import java.time.Instant;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

class RateLimitFilterTest {

    @AfterEach
    void clearContext() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void limitsAuthRequestsPerIpAndSetsRetryAfter() throws Exception {
        RateLimitFilter filter = new RateLimitFilter(true, 2, 10, 10, false);
        FilterChain chain = mock(FilterChain.class);

        for (int i = 0; i < 2; i++) {
            MockHttpServletRequest req = new MockHttpServletRequest("POST", "/api/v1/auth/login");
            req.setRemoteAddr("10.0.0.1");
            MockHttpServletResponse res = new MockHttpServletResponse();
            filter.doFilter(req, res, chain);
            assertEquals(200, res.getStatus());
        }

        // X-Forwarded-For must be ignored when trustProxy=false.
        MockHttpServletRequest blocked = new MockHttpServletRequest("POST", "/api/v1/auth/login");
        blocked.setRemoteAddr("10.0.0.1");
        blocked.addHeader("X-Forwarded-For", "198.51.100.42");
        MockHttpServletResponse blockedRes = new MockHttpServletResponse();
        filter.doFilter(blocked, blockedRes, chain);

        assertEquals(429, blockedRes.getStatus());
        assertNotNull(blockedRes.getHeader(HttpHeaders.RETRY_AFTER));
        assertTrue(Integer.parseInt(blockedRes.getHeader(HttpHeaders.RETRY_AFTER)) >= 1);
        verify(chain, times(2)).doFilter(org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.any());
    }

    @Test
    void honorsForwardedForWhenTrustProxyEnabled() throws Exception {
        RateLimitFilter filter = new RateLimitFilter(true, 1, 10, 10, true);
        FilterChain chain = mock(FilterChain.class);

        MockHttpServletRequest reqA = new MockHttpServletRequest("POST", "/api/v1/auth/login");
        reqA.setRemoteAddr("10.0.0.2");
        reqA.addHeader("X-Forwarded-For", "203.0.113.10, 10.0.0.2");
        filter.doFilter(reqA, new MockHttpServletResponse(), chain);

        MockHttpServletRequest reqB = new MockHttpServletRequest("POST", "/api/v1/auth/login");
        reqB.setRemoteAddr("10.0.0.2");
        reqB.addHeader("X-Forwarded-For", "203.0.113.11, 10.0.0.2");
        MockHttpServletResponse resB = new MockHttpServletResponse();
        filter.doFilter(reqB, resB, chain);

        assertEquals(200, resB.getStatus());
        verify(chain, times(2)).doFilter(org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.any());
    }

    @Test
    void isolatesAssistantAndCopilotLimitsPerAuthenticatedUser() throws Exception {
        RateLimitFilter filter = new RateLimitFilter(true, 20, 1, 1, false);
        FilterChain chain = mock(FilterChain.class);

        setUser("user-a");
        MockHttpServletResponse okA = new MockHttpServletResponse();
        filter.doFilter(new MockHttpServletRequest("POST", "/api/v1/assistant"), okA, chain);
        assertEquals(200, okA.getStatus());

        MockHttpServletResponse blockedA = new MockHttpServletResponse();
        filter.doFilter(new MockHttpServletRequest("POST", "/api/v1/assistant"), blockedA, chain);
        assertEquals(429, blockedA.getStatus());

        // Copilot has its own bucket for the same user.
        MockHttpServletResponse copilotA = new MockHttpServletResponse();
        filter.doFilter(new MockHttpServletRequest("POST", "/api/v1/assistant/copilot"), copilotA, chain);
        assertEquals(200, copilotA.getStatus());

        // User B is unaffected by user A's limit.
        setUser("user-b");
        MockHttpServletResponse okB = new MockHttpServletResponse();
        filter.doFilter(new MockHttpServletRequest("POST", "/api/v1/assistant"), okB, chain);
        assertEquals(200, okB.getStatus());
    }

    private static void setUser(String subject) {
        Jwt jwt = Jwt.withTokenValue("tok")
                .header("alg", "HS256")
                .subject(subject)
                .issuedAt(Instant.now())
                .expiresAt(Instant.now().plusSeconds(60))
                .build();
        SecurityContextHolder.getContext().setAuthentication(new JwtAuthenticationToken(jwt));
    }
}
