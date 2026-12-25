package com.mamr.management_portal_backend.auth.business.security;

import com.mamr.management_portal_backend.auth.presentation.dto.response.TokenExpiryDto;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.io.Decoders;
import io.jsonwebtoken.security.Keys;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import javax.crypto.SecretKey;
import java.time.Instant;
import java.util.Date;
import java.util.HashMap;
import java.util.Map;

@Service
public class JwtService {

    public static final String CLAIM_USER_ID = "userId";
    public static final String CLAIM_ROLE = "role";
    public static final String CLAIM_AUTH_VERSION = "authVersion";

    private final SecretKey secretKey;
    private final long jwtExpirationMs;

    public JwtService(@Value("${jwt.secret}") String base64Secret, @Value("${jwt.expiration:28800000}") long jwtExpirationMs) {
        if (base64Secret == null || base64Secret.isBlank()) {
            throw new IllegalStateException("jwt.secret must be configured");
        }
        byte[] keyBytes = Decoders.BASE64.decode(base64Secret.trim());
        if (keyBytes.length < 32) {
            throw new IllegalStateException("jwt.secret must decode to at least 32 bytes for HS256");
        }
        this.secretKey = Keys.hmacShaKeyFor(keyBytes);
        this.jwtExpirationMs = jwtExpirationMs;
    }

    // Token generation

    public TokenExpiryDto generateToken(UserPrincipal principal) {
        Map<String, Object> claims = new HashMap<>();
        claims.put(CLAIM_USER_ID, principal.getUserId().toString());
        claims.put(CLAIM_ROLE, principal.getRole().name());
        claims.put(CLAIM_AUTH_VERSION, principal.getAuthVersion());

        Instant now = Instant.now();
        Instant expiry = now.plusMillis(jwtExpirationMs);

        String token = Jwts.builder()
                .claims(claims)
                .subject(principal.getUsername())
                .issuedAt(Date.from(now))
                .expiration(Date.from(expiry))
                .signWith(secretKey, Jwts.SIG.HS256)
                .compact();

        return new TokenExpiryDto(token, expiry);
    }

    // Token parsing and validation

    public Claims parseClaims(String token) {
        return Jwts.parser()
                .verifyWith(secretKey)
                .build()
                .parseSignedClaims(token)
                .getPayload();
    }

    public boolean isClaimsValidForPrincipal(Claims claims, UserPrincipal principal) {
        String subject = claims.getSubject();
        Date expiration = claims.getExpiration();
        Integer tokenAuthVersion = claims.get(CLAIM_AUTH_VERSION, Integer.class);

        if (subject == null || !subject.equals(principal.getUsername())) {
            return false;
        }
        if (expiration == null || expiration.before(new Date())) {
            return false;
        }
        return tokenAuthVersion != null && tokenAuthVersion.equals(principal.getAuthVersion());
    }
}
