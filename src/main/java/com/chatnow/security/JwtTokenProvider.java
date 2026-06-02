package com.chatnow.security;

import io.jsonwebtoken.*;
import io.jsonwebtoken.security.Keys;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.util.Date;
import java.util.HashMap;
import java.util.Map;

/**
 * Replaces jwt.sign() / jwt.verify() from Node.js jsonwebtoken package.
 * Tokens are valid for 30 days (same as Node.js version).
 */
@Component
public class JwtTokenProvider {

    @Value("${app.jwt.secret}")
    private String secret;

    @Value("${app.jwt.expiration-days}")
    private int expirationDays;

    private SecretKey getSigningKey() {
        byte[] keyBytes = secret.getBytes(StandardCharsets.UTF_8);
        // Pad to 256 bits if needed
        if (keyBytes.length < 32) {
            byte[] padded = new byte[32];
            System.arraycopy(keyBytes, 0, padded, 0, keyBytes.length);
            keyBytes = padded;
        }
        return Keys.hmacShaKeyFor(keyBytes);
    }

    /** Equivalent to jwt.sign(payload, secret, { expiresIn: '30d' }) */
    public String createToken(String username, String language, String avatar, boolean isGuest) {
        Map<String, Object> claims = new HashMap<>();
        claims.put("username", username);
        claims.put("language", language);
        claims.put("avatar", avatar);
        claims.put("isGuest", isGuest);

        long now = System.currentTimeMillis();
        long expiry = now + (long) expirationDays * 24 * 60 * 60 * 1000;

        return Jwts.builder()
                .claims(claims)
                .subject(username)
                .issuedAt(new Date(now))
                .expiration(new Date(expiry))
                .signWith(getSigningKey())
                .compact();
    }

    /** Equivalent to jwt.verify(token, secret) — returns null on failure */
    public Claims verifyToken(String token) {
        if (token == null || token.isBlank()) return null;
        try {
            return Jwts.parser()
                    .verifyWith(getSigningKey())
                    .build()
                    .parseSignedClaims(token)
                    .getPayload();
        } catch (JwtException | IllegalArgumentException e) {
            return null;
        }
    }

    public String getUsername(Claims claims) {
        return claims.get("username", String.class);
    }

    public String getLanguage(Claims claims) {
        return claims.getOrDefault("language", "en").toString();
    }

    public String getAvatar(Claims claims) {
        return claims.getOrDefault("avatar", "👤").toString();
    }

    public boolean isGuest(Claims claims) {
        Object v = claims.get("isGuest");
        return Boolean.TRUE.equals(v);
    }
}
