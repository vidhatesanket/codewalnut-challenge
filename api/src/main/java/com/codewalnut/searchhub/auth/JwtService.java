package com.codewalnut.searchhub.auth;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Date;
import java.util.List;

import javax.crypto.SecretKey;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

@Service
public class JwtService {
    private final String issuer;
    private final long ttlMinutes;
    private final SecretKey key;

    public JwtService(@Value("${searchhub.jwt.issuer}") String issuer,
            @Value("${searchhub.jwt.secret}") String secret,
            @Value("${searchhub.jwt.ttl-minutes}") long ttlMinutes) {
        this.issuer = issuer;
        this.ttlMinutes = ttlMinutes;
        this.key = Keys.hmacShaKeyFor(secret.getBytes(StandardCharsets.UTF_8));
    }

    public String issue(UserAccount account) {
        Instant now = Instant.now();
        return Jwts.builder().issuer(issuer).subject(account.username())
                .claim("roles", List.of(account.role()))
                .issuedAt(Date.from(now)).expiration(Date.from(now.plusSeconds(ttlMinutes * 60)))
                .signWith(key).compact();
    }

    public Claims verify(String token) {
        return Jwts.parser().verifyWith(key).requireIssuer(issuer).build()
                .parseSignedClaims(token).getPayload();
    }
}
