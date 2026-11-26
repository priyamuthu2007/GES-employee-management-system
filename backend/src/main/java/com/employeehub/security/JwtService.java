package com.employeehub.security;

import com.employeehub.user.AppUser;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.io.Decoders;
import io.jsonwebtoken.security.Keys;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import javax.crypto.SecretKey;
import java.time.Instant;
import java.util.Date;

@Service
public class JwtService {
    private final SecretKey key;
    private final long expirationMs;

    public JwtService(@Value("${app.jwt.secret}") String secret, @Value("${app.jwt.expiration-ms}") long expirationMs) {
        byte[] decoded = Decoders.BASE64.decode(secret);
        if (decoded.length < 32) throw new IllegalArgumentException("JWT_SECRET must be a base64-encoded key of at least 32 bytes.");
        if (expirationMs <= 0) throw new IllegalArgumentException("JWT_EXPIRATION_MS must be greater than zero.");
        this.key = Keys.hmacShaKeyFor(decoded);
        this.expirationMs = expirationMs;
    }

    public String issue(AppUser user) {
        Instant now = Instant.now();
        return Jwts.builder().subject(user.getEmail()).claim("role", user.getRole().name())
                .claim("ver", user.getTokenVersion())
                .issuedAt(Date.from(now)).expiration(Date.from(now.plusMillis(expirationMs)))
                .signWith(key).compact();
    }

    public String subject(String token) {
        return claims(token).getSubject();
    }

    public boolean isValid(String token, String email, long tokenVersion) {
        Claims tokenClaims = claims(token);
        Date issuedAt = tokenClaims.getIssuedAt();
        Date expiration = tokenClaims.getExpiration();
        Number version = tokenClaims.get("ver", Number.class);
        return email.equalsIgnoreCase(tokenClaims.getSubject())
                && issuedAt != null
                && !issuedAt.after(new Date())
                && expiration != null
                && expiration.after(new Date())
                && version != null
                && version.longValue() == tokenVersion;
    }

    private Claims claims(String token) {
        return Jwts.parser().verifyWith(key).build().parseSignedClaims(token).getPayload();
    }
}
