package org.example.todobackend.security.jwt;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.Date;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class JwtTokenProviderTest {

    private static final String SECRET = "0123456789abcdef0123456789abcdef";
    private static final String OTHER_SECRET = "fedcba9876543210fedcba9876543210";
    private static final Instant NOW = Instant.now().truncatedTo(ChronoUnit.MILLIS);

    @Test
    void issuesAndParsesTokenWithUserId() {
        JwtTokenProvider provider = provider(SECRET, NOW);

        String token = provider.issueToken("user-1", Set.of("USER"));

        assertThat(provider.parse(token)).contains(new JwtPrincipal("user-1", Set.of("USER")));
    }

    @Test
    void tokenExpiresAfterConfiguredTtl() {
        JwtTokenProvider provider = provider(SECRET, NOW);

        String token = provider.issueToken("user-1", Set.of("USER"));
        Claims claims = Jwts.parser()
                .verifyWith(Keys.hmacShaKeyFor(SECRET.getBytes(StandardCharsets.UTF_8)))
                .build()
                .parseSignedClaims(token)
                .getPayload();

        assertThat(Duration.between(claims.getIssuedAt().toInstant(), claims.getExpiration().toInstant()))
                .isEqualTo(Duration.ofDays(7));
    }

    @Test
    void rejectsExpiredToken() {
        JwtTokenProvider oldProvider = provider(SECRET, NOW.minus(Duration.ofDays(8)));
        String expiredToken = oldProvider.issueToken("user-1", Set.of("USER"));

        JwtTokenProvider provider = provider(SECRET, NOW);

        assertThat(provider.parse(expiredToken)).isEmpty();
    }

    @Test
    void rejectsTamperedToken() {
        JwtTokenProvider provider = provider(SECRET, NOW);
        String token = provider.issueToken("user-1", Set.of("USER"));

        assertThat(provider.parse(token + "x")).isEmpty();
    }

    @Test
    void rejectsTokenSignedWithAnotherSecret() {
        JwtTokenProvider otherProvider = provider(OTHER_SECRET, NOW);
        String token = otherProvider.issueToken("user-1", Set.of("USER"));

        JwtTokenProvider provider = provider(SECRET, NOW);

        assertThat(provider.parse(token)).isEmpty();
    }

    @Test
    void rejectsBlankTokens() {
        JwtTokenProvider provider = provider(SECRET, NOW);

        assertThat(provider.parse(null)).isEmpty();
        assertThat(provider.parse("")).isEmpty();
        assertThat(provider.parse("   ")).isEmpty();
    }

    @Test
    void rejectsTokenWithoutRolesClaim() {
        JwtTokenProvider provider = provider(SECRET, NOW);
        String token = Jwts.builder()
                .subject("user-1")
                .issuedAt(Date.from(NOW))
                .expiration(Date.from(NOW.plus(Duration.ofDays(7))))
                .signWith(Keys.hmacShaKeyFor(SECRET.getBytes(StandardCharsets.UTF_8)), Jwts.SIG.HS256)
                .compact();

        assertThat(provider.parse(token)).isEmpty();
    }

    @Test
    void refusesBlankUserId() {
        JwtTokenProvider provider = provider(SECRET, NOW);

        assertThatThrownBy(() -> provider.issueToken(" ", Set.of("USER")))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void refusesBlankRoleCode() {
        JwtTokenProvider provider = provider(SECRET, NOW);

        assertThatThrownBy(() -> provider.issueToken("user-1", Set.of(" ")))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void refusesMissingOrShortSecret() {
        JwtProperties blank = new JwtProperties();
        blank.setSecret(" ");
        assertThatThrownBy(() -> new JwtTokenProvider(blank, Clock.systemUTC()))
                .isInstanceOf(IllegalStateException.class);

        JwtProperties shortSecret = new JwtProperties();
        shortSecret.setSecret("too-short");
        assertThatThrownBy(() -> new JwtTokenProvider(shortSecret, Clock.systemUTC()))
                .isInstanceOf(IllegalStateException.class);
    }

    @Test
    void refusesNonPositiveTtl() {
        JwtProperties properties = new JwtProperties();
        properties.setSecret(SECRET);
        properties.setTtl(Duration.ZERO);

        assertThatThrownBy(() -> new JwtTokenProvider(properties, Clock.systemUTC()))
                .isInstanceOf(IllegalStateException.class);
    }

    private JwtTokenProvider provider(String secret, Instant instant) {
        JwtProperties properties = new JwtProperties();
        properties.setSecret(secret);
        properties.setTtl(Duration.ofDays(7));
        return new JwtTokenProvider(properties, Clock.fixed(instant, ZoneOffset.UTC));
    }
}
