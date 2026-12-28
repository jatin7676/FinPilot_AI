package com.finpilot.auth;

import com.finpilot.auth.AuthDtos.AuthResponse;
import com.finpilot.auth.AuthDtos.Credentials;
import com.finpilot.auth.AuthDtos.UserSummary;
import com.finpilot.security.SessionCookies;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@RestController
@RequestMapping("/api/v1/auth")
public class AuthController {
    private final AuthService authService;
    private final boolean cookieSecure;

    public AuthController(AuthService authService,
            @Value("${finpilot.security.cookie-secure:true}") boolean cookieSecure) {
        this.authService = authService;
        this.cookieSecure = cookieSecure;
    }

    @PostMapping("/register")
    @ResponseStatus(HttpStatus.CREATED)
    public AuthResponse register(@Valid @RequestBody Credentials request, HttpServletResponse response) {
        AuthResponse auth = authService.register(request);
        response.addHeader(HttpHeaders.SET_COOKIE, SessionCookies.create(auth.accessToken(), cookieSecure).toString());
        return auth;
    }

    @PostMapping("/login")
    public AuthResponse login(@Valid @RequestBody Credentials request, HttpServletResponse response) {
        AuthResponse auth = authService.login(request);
        response.addHeader(HttpHeaders.SET_COOKIE, SessionCookies.create(auth.accessToken(), cookieSecure).toString());
        return auth;
    }

    @PostMapping("/logout")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void logout(HttpServletResponse response) {
        response.addHeader(HttpHeaders.SET_COOKIE, SessionCookies.clear(cookieSecure).toString());
    }

    @GetMapping("/me")
    public UserSummary me(@AuthenticationPrincipal Jwt jwt) {
        return new UserSummary(UUID.fromString(jwt.getSubject()), jwt.getClaimAsString("email"));
    }
}
