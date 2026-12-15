package org.example.todobackend.security.jwt;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.springframework.stereotype.Component;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Collection;
import java.util.Collections;
import java.util.Date;
import java.util.LinkedHashSet;
import java.util.Optional;
import java.util.Set;

@Component
public class JwtTokenProvider {

    private static final int MIN_SECRET_BYTES = 32;

    private static final String ROLES_CLAIM = "roles";

    private final SecretKey signingKey;

    private final Duration ttl;

    private final Clock clock;

    public JwtTokenProvider(JwtProperties properties, Clock clock) {
        String secret = properties.getSecret();
        if (secret == null || secret.isBlank()) {
            throw new IllegalStateException("app.jwt.secret is required; set the JWT_SECRET environment variable");
        }
        byte[] secretBytes = secret.getBytes(StandardCharsets.UTF_8);
        if (secretBytes.length < MIN_SECRET_BYTES) {
            throw new IllegalStateException("app.jwt.secret must be at least 32 bytes");
        }
        Duration configuredTtl = properties.getTtl();
        if (configuredTtl == null || configuredTtl.isZero() || configuredTtl.isNegative()) {
            throw new IllegalStateException("app.jwt.ttl must be positive");
        }
        this.signingKey = Keys.hmacShaKeyFor(secretBytes);
        this.ttl = configuredTtl;
        this.clock = clock;
    }

    public String issueToken(String userId, Set<String> roles) {
        if (userId == null || userId.isBlank()) {
            throw new IllegalArgumentException("userId must not be blank");
        }
        if (roles == null) {
            throw new IllegalArgumentException("roles must not be null");
        }
        if (roles.stream().anyMatch(role -> role == null || role.isBlank())) {
            throw new IllegalArgumentException("roles must contain non-blank codes");
        }
        Instant now = clock.instant();
        return Jwts.builder().subject(userId).claim(ROLES_CLAIM, roles).issuedAt(Date.from(now)).expiration(
            Date.from(now.plus(ttl))).signWith(signingKey, Jwts.SIG.HS256).compact();
    }

    public Optional<JwtPrincipal> parse(String token) {
        if (token == null || token.isBlank()) {
            return Optional.empty();
        }
        try {
            Claims claims = Jwts.parser().verifyWith(signingKey).build().parseSignedClaims(token).getPayload();
            String userId = claims.getSubject();
            if (userId == null || userId.isBlank()) {
                return Optional.empty();
            }
            Date expiration = claims.getExpiration();
            if (expiration == null || !expiration.toInstant().isAfter(clock.instant())) {
                return Optional.empty();
            }
            Object rolesClaim = claims.get(ROLES_CLAIM);
            if (!(rolesClaim instanceof Collection<?> roleValues)) {
                return Optional.empty();
            }
            Set<String> roles = new LinkedHashSet<>();
            for (Object roleValue : roleValues) {
                if (!(roleValue instanceof String roleCode) || roleCode.isBlank()) {
                    return Optional.empty();
                }
                roles.add(roleCode);
            }
            return Optional.of(new JwtPrincipal(userId, Collections.unmodifiableSet(roles)));
        } catch (JwtException | IllegalArgumentException exception) {
            return Optional.empty();
        }
    }

    public Duration ttl() {
        return ttl;
    }
}
