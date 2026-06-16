package com.atm.security;

import com.atm.config.AppProperties;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.util.Date;
import java.util.List;

/**
 * Issues and validates stateless JWT access tokens.
 */
@Slf4j
@Component
public class JwtTokenProvider {

    private final SecretKey key;
    private final long accessExpMs;
    private final String issuer;

    public JwtTokenProvider(AppProperties properties) {
        this.key = Keys.hmacShaKeyFor(properties.getJwt().getSecret().getBytes(StandardCharsets.UTF_8));
        this.accessExpMs = properties.getJwt().getAccessTokenExpirationMs();
        this.issuer = properties.getJwt().getIssuer();
    }

    public String generateAccessToken(String username, List<String> roles) {
        return generateAccessToken(username, roles, null);
    }

    /**
     * Access token optionally carrying a session id ({@code sid}) claim. The
     * sid binds the token to a single server-side session so a newer login can
     * invalidate older tokens.
     */
    public String generateAccessToken(String username, List<String> roles, String sessionId) {
        Date now = new Date();
        Date expiry = new Date(now.getTime() + accessExpMs);
        var builder = Jwts.builder()
                .issuer(issuer)
                .subject(username)
                .claim("roles", roles)
                .issuedAt(now)
                .expiration(expiry);
        if (sessionId != null) {
            builder.claim("sid", sessionId);
        }
        return builder.signWith(key).compact();
    }

    /**
     * Short-lived, single-purpose token (e.g. the login OTP challenge). The
     * {@code purpose} claim must be checked by the consumer so these tokens are
     * not interchangeable with access tokens.
     */
    public String generatePurposeToken(String subject, String purpose, long ttlMs) {
        Date now = new Date();
        Date expiry = new Date(now.getTime() + ttlMs);
        return Jwts.builder()
                .issuer(issuer)
                .subject(subject)
                .claim("purpose", purpose)
                .issuedAt(now)
                .expiration(expiry)
                .signWith(key)
                .compact();
    }

    public long getAccessTokenExpirationMs() {
        return accessExpMs;
    }

    public String getUsername(String token) {
        return parse(token).getSubject();
    }

    /** Session id ({@code sid}) embedded in an access token, or {@code null}. */
    public String getSessionId(String token) {
        Object sid = parse(token).get("sid");
        return sid == null ? null : sid.toString();
    }

    /** Value of the {@code purpose} claim, or {@code null} for ordinary tokens. */
    public String getPurpose(String token) {
        Object purpose = parse(token).get("purpose");
        return purpose == null ? null : purpose.toString();
    }

    public boolean isValid(String token) {
        try {
            parse(token);
            return true;
        } catch (Exception ex) {
            log.debug("Invalid JWT: {}", ex.getMessage());
            return false;
        }
    }

    private Claims parse(String token) {
        return Jwts.parser()
                .verifyWith(key)
                .requireIssuer(issuer)
                .build()
                .parseSignedClaims(token)
                .getPayload();
    }
}
