package com.finpilot.auth;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.UUID;

import com.finpilot.auth.AuthDtos.AuthResponse;
import com.finpilot.auth.AuthDtos.Credentials;
import com.finpilot.auth.AuthDtos.UserSummary;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class AuthService {
    private static final long TOKEN_HOURS = 12;
    private final JdbcTemplate jdbc;
    private final PasswordEncoder passwordEncoder;
    private final JwtEncoder jwtEncoder;

    public AuthService(JdbcTemplate jdbc, PasswordEncoder passwordEncoder, JwtEncoder jwtEncoder) {
        this.jdbc = jdbc;
        this.passwordEncoder = passwordEncoder;
        this.jwtEncoder = jwtEncoder;
    }

    @Transactional
    public AuthResponse register(Credentials request) {
        String email = normalizeEmail(request.email());
        UUID id = UUID.randomUUID();
        try {
            jdbc.update("INSERT INTO finpilot.app_users (id, email, password_hash) VALUES (?, ?, ?)",
                    id, email, passwordEncoder.encode(request.password()));
        } catch (DuplicateKeyException exception) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "An account with this email already exists.");
        }
        jdbc.update("INSERT INTO finpilot.user_profiles (user_id) VALUES (?)", id);
        return issueToken(id, email);
    }

    public AuthResponse login(Credentials request) {
        String email = normalizeEmail(request.email());
        var users = jdbc.query("SELECT id, email, password_hash FROM finpilot.app_users WHERE LOWER(email) = ?",
                (rs, row) -> new UserRow(rs.getObject("id", UUID.class), rs.getString("email"), rs.getString("password_hash")), email);
        if (users.isEmpty() || !passwordEncoder.matches(request.password(), users.getFirst().passwordHash())) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Email or password is incorrect.");
        }
        UserRow user = users.getFirst();
        return issueToken(user.id(), user.email());
    }

    private AuthResponse issueToken(UUID id, String email) {
        Instant now = Instant.now();
        Instant expiresAt = now.plus(TOKEN_HOURS, ChronoUnit.HOURS);
        JwtClaimsSet claims = JwtClaimsSet.builder()
                .issuer("finpilot-api").issuedAt(now).expiresAt(expiresAt)
                .subject(id.toString()).claim("email", email).build();
        String token = jwtEncoder.encode(JwtEncoderParameters.from(
                JwsHeader.with(MacAlgorithm.HS256).build(), claims)).getTokenValue();
        return new AuthResponse(token, expiresAt, new UserSummary(id, email));
    }

    private String normalizeEmail(String email) {
        return email.trim().toLowerCase(java.util.Locale.ROOT);
    }

    private record UserRow(UUID id, String email, String passwordHash) {}
}
