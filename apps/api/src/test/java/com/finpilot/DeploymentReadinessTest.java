package com.finpilot;

import com.finpilot.security.SessionCookies;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.options;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class DeploymentReadinessTest {
    @Autowired MockMvc mvc;
    @Autowired JwtEncoder jwtEncoder;

    @Test
    void healthEndpointsArePublicWhileSensitiveActuatorEndpointsStayClosed() throws Exception {
        mvc.perform(get("/api/v1/health"))
                .andExpect(status().isOk())
                .andExpect(header().string("X-Content-Type-Options", "nosniff"))
                .andExpect(header().string("X-Frame-Options", "DENY"))
                .andExpect(header().string("Referrer-Policy", "strict-origin-when-cross-origin"));
        mvc.perform(get("/actuator/health")).andExpect(status().isOk());

        // SPA root path is publicly permitted (not blocked with 401; 404 is expected in unit tests without static bundle).
        int rootStatus = mvc.perform(get("/")).andReturn().getResponse().getStatus();
        assertTrue(rootStatus != 401 && rootStatus != 403);

        // Sensitive actuator endpoints are not publicly exposed.
        int envStatus = mvc.perform(get("/actuator/env")).andReturn().getResponse().getStatus();
        int beansStatus = mvc.perform(get("/actuator/beans")).andReturn().getResponse().getStatus();
        int configStatus = mvc.perform(get("/actuator/configprops")).andReturn().getResponse().getStatus();
        assertEquals(true, envStatus == 401 || envStatus == 404);
        assertEquals(true, beansStatus == 401 || beansStatus == 404);
        assertEquals(true, configStatus == 401 || configStatus == 404);
    }

    @Test
    void allPrivateEndpointsRequireValidAuthentication() throws Exception {
        mvc.perform(get("/api/v1/profile")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/v1/goals")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/v1/investments?type=SIP")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/v1/financial/summary")).andExpect(status().isUnauthorized());
        mvc.perform(post("/api/v1/financial/goal-projection").contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isUnauthorized());
        mvc.perform(post("/api/v1/financial/fd-scenario").contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isUnauthorized());
        mvc.perform(post("/api/v1/financial/sip-scenario").contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isUnauthorized());
        mvc.perform(get("/api/v1/research/funds")).andExpect(status().isUnauthorized());
        mvc.perform(post("/api/v1/assistant").contentType(MediaType.APPLICATION_JSON).content("{\"message\":\"hi\"}"))
                .andExpect(status().isUnauthorized());
        mvc.perform(post("/api/v1/assistant/copilot").contentType(MediaType.APPLICATION_JSON).content("{\"message\":\"hi\"}"))
                .andExpect(status().isUnauthorized());
        mvc.perform(delete("/api/v1/assistant/{id}", UUID.randomUUID())).andExpect(status().isUnauthorized());
    }

    @Test
    void rejectsWrongIssuerAndTamperedTokens() throws Exception {
        mvc.perform(get("/api/v1/profile").header(HttpHeaders.AUTHORIZATION, "Bearer not-a-real-jwt"))
                .andExpect(status().isUnauthorized());

        Instant now = Instant.now();
        JwtClaimsSet wrongIssuerClaims = JwtClaimsSet.builder()
                .issuer("https://other-issuer.example.com")
                .issuedAt(now)
                .expiresAt(now.plus(1, ChronoUnit.HOURS))
                .subject(UUID.randomUUID().toString())
                .build();
        String wrongIssuerToken = jwtEncoder.encode(JwtEncoderParameters.from(
                JwsHeader.with(MacAlgorithm.HS256).build(), wrongIssuerClaims)).getTokenValue();

        mvc.perform(get("/api/v1/profile").header(HttpHeaders.AUTHORIZATION, "Bearer " + wrongIssuerToken))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void corsAllowsConfiguredOriginsAndBlocksUntrustedOrigins() throws Exception {
        mvc.perform(options("/api/v1/health")
                        .header(HttpHeaders.ORIGIN, "http://localhost:5173")
                        .header(HttpHeaders.ACCESS_CONTROL_REQUEST_METHOD, "GET"))
                .andExpect(status().isOk())
                .andExpect(header().string(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN, "http://localhost:5173"))
                .andExpect(header().string(HttpHeaders.ACCESS_CONTROL_ALLOW_CREDENTIALS, "true"));

        mvc.perform(options("/api/v1/health")
                        .header(HttpHeaders.ORIGIN, "https://app.finpilot.example")
                        .header(HttpHeaders.ACCESS_CONTROL_REQUEST_METHOD, "GET"))
                .andExpect(status().isOk())
                .andExpect(header().string(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN, "https://app.finpilot.example"))
                .andExpect(header().string(HttpHeaders.ACCESS_CONTROL_ALLOW_CREDENTIALS, "true"));

        mvc.perform(options("/api/v1/health")
                        .header(HttpHeaders.ORIGIN, "https://evil.example.com")
                        .header(HttpHeaders.ACCESS_CONTROL_REQUEST_METHOD, "GET"))
                .andExpect(status().isForbidden());
    }

    @Test
    void httpOnlyCookieAuthWorksWithCsrfOriginGuardAndLogoutClear() throws Exception {
        String secureCookie = SessionCookies.create("sample", true).toString();
        assertTrue(secureCookie.contains("HttpOnly"));
        assertTrue(secureCookie.contains("Secure"));
        assertTrue(secureCookie.contains("SameSite=Lax"));

        MvcResult reg = mvc.perform(post("/api/v1/auth/register").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"cookie-user@example.com\",\"password\":\"strong-cookie-pass-1\"}"))
                .andExpect(status().isCreated())
                .andReturn();
        String setCookie = reg.getResponse().getHeader(HttpHeaders.SET_COOKIE);
        assertNotNull(setCookie);
        assertTrue(setCookie.contains("finpilot_session="));
        assertTrue(setCookie.contains("HttpOnly"));
        assertTrue(setCookie.contains("SameSite=Lax"));
        assertTrue(setCookie.contains("Path=/api/v1"));

        Cookie sessionCookie = reg.getResponse().getCookie(SessionCookies.COOKIE_NAME);
        assertNotNull(sessionCookie);

        // Cookie alone authenticates safe GET requests.
        mvc.perform(get("/api/v1/auth/me").cookie(sessionCookie))
                .andExpect(status().isOk());
        mvc.perform(get("/api/v1/profile").cookie(sessionCookie))
                .andExpect(status().isOk());

        // Cross-origin state-changing cookie request is blocked by CSRF guard.
        mvc.perform(post("/api/v1/goals").cookie(sessionCookie)
                        .header(HttpHeaders.ORIGIN, "https://evil.example.com")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"Blocked\",\"targetAmount\":10000,\"targetDate\":\"2030-01-01\",\"priority\":\"LOW\"}"))
                .andExpect(status().isForbidden());

        // Same-origin / configured-origin state-changing cookie request succeeds.
        mvc.perform(post("/api/v1/goals").cookie(sessionCookie)
                        .header(HttpHeaders.ORIGIN, "http://localhost:5173")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"Allowed\",\"targetAmount\":10000,\"targetDate\":\"2030-01-01\",\"priority\":\"LOW\"}"))
                .andExpect(status().isCreated());

        // Logout clears cookie with Max-Age=0.
        MvcResult logout = mvc.perform(post("/api/v1/auth/logout").cookie(sessionCookie)
                        .header(HttpHeaders.ORIGIN, "http://localhost:5173"))
                .andExpect(status().isNoContent())
                .andReturn();
        String clearedCookie = logout.getResponse().getHeader(HttpHeaders.SET_COOKIE);
        assertNotNull(clearedCookie);
        assertTrue(clearedCookie.contains("Max-Age=0"));
    }

    @Test
    void copilotValidatesInputsAndFailsClosedWhenAssistantIsDisabled() throws Exception {
        String token = register("deploy-copilot@example.com", "strong-deploy-pass-1");

        mvc.perform(post("/api/v1/assistant/copilot").header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"message\":\"   \",\"pageContext\":\"fd\"}"))
                .andExpect(status().isBadRequest());

        String tooLong = "x".repeat(1001);
        mvc.perform(post("/api/v1/assistant/copilot").header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"message\":\"" + tooLong + "\",\"pageContext\":\"fd\"}"))
                .andExpect(status().isBadRequest());

        String snapshotTooLong = "s".repeat(601);
        mvc.perform(post("/api/v1/assistant/copilot").header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"message\":\"Hi\",\"pageContext\":\"fd\",\"screenSnapshot\":\"" + snapshotTooLong + "\"}"))
                .andExpect(status().isBadRequest());

        // Assistant is disabled by default in test properties -> fails closed with 503.
        mvc.perform(post("/api/v1/assistant/copilot").header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"message\":\"Explain compounding\",\"pageContext\":\"fd\"}"))
                .andExpect(status().isServiceUnavailable());
    }

    private String register(String email, String password) throws Exception {
        MvcResult result = mvc.perform(post("/api/v1/auth/register").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + email + "\",\"password\":\"" + password + "\"}"))
                .andExpect(status().isCreated()).andReturn();
        String json = result.getResponse().getContentAsString();
        var matcher = java.util.regex.Pattern.compile("\"accessToken\":\"([^\"]+)\"").matcher(json);
        if (!matcher.find()) throw new AssertionError("Missing accessToken");
        return matcher.group(1);
    }
}
