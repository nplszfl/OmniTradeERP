package com.crossborder.erp.gateway.filter;

import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.junit.jupiter.api.Test;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.util.Date;

import static org.junit.jupiter.api.Assertions.*;

/**
 * 网关 JWT 校验器单元测试
 *
 * @author Huanghuixiang
 */
class JwtTokenVerifierTest {

    private static final String SECRET = "verifier-test-secret-at-least-32-bytes-long!";
    private static final SecretKey KEY = Keys.hmacShaKeyFor(SECRET.getBytes(StandardCharsets.UTF_8));

    @Test
    void shouldRejectShortSecretAtStartup() {
        IllegalStateException ex = assertThrows(IllegalStateException.class,
            () -> new JwtTokenVerifier("too-short"));
        assertTrue(ex.getMessage().contains("32"));
    }

    @Test
    void shouldRejectNullSecret() {
        assertThrows(IllegalStateException.class, () -> new JwtTokenVerifier(null));
    }

    @Test
    void shouldVerifyValidToken() {
        JwtTokenVerifier verifier = new JwtTokenVerifier(SECRET);
        String token = Jwts.builder()
            .claim("userId", "1")
            .claim("type", "access")
            .expiration(new Date(System.currentTimeMillis() + 3600_000L))
            .signWith(KEY)
            .compact();

        assertEquals("1", verifier.verify(token).get("userId", String.class));
    }

    @Test
    void shouldThrowOnInvalidSignature() {
        JwtTokenVerifier verifier = new JwtTokenVerifier(SECRET);
        SecretKey other = Keys.hmacShaKeyFor(
            "other-secret-key-at-least-32-bytes-long!!!!!".getBytes(StandardCharsets.UTF_8));
        String token = Jwts.builder()
            .claim("userId", "1")
            .expiration(new Date(System.currentTimeMillis() + 3600_000L))
            .signWith(other)
            .compact();

        assertThrows(JwtException.class, () -> verifier.verify(token));
    }

    @Test
    void shouldTreatTokenWithoutTypeClaimAsAccess() {
        JwtTokenVerifier verifier = new JwtTokenVerifier(SECRET);
        String token = Jwts.builder()
            .subject("u1")
            .expiration(new Date(System.currentTimeMillis() + 3600_000L))
            .signWith(KEY)
            .compact();

        assertTrue(verifier.isAccessToken(verifier.verify(token)),
            "erp-tenant-service 签的 token 不带 type claim，必须按 access 处理，否则租户全线 401");
    }

    @Test
    void shouldIdentifyRefreshToken() {
        JwtTokenVerifier verifier = new JwtTokenVerifier(SECRET);
        String token = Jwts.builder()
            .claim("userId", "1")
            .claim("type", "refresh")
            .expiration(new Date(System.currentTimeMillis() + 3600_000L))
            .signWith(KEY)
            .compact();

        assertFalse(verifier.isAccessToken(verifier.verify(token)));
    }
}
