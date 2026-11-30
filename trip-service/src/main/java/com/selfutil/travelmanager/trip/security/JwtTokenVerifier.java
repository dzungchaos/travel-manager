package com.selfutil.travelmanager.trip.security;

import com.selfutil.travelmanager.trip.config.JwtProperties;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import org.springframework.stereotype.Component;

import java.security.KeyFactory;
import java.security.PublicKey;
import java.security.spec.X509EncodedKeySpec;
import java.util.Base64;
import java.util.Optional;

/**
 * Layer: security. Verifies JWTs issued by user-service (resource-server role only —
 * trip-service never issues tokens). RS256 asymmetric verification — only holds the public
 * key, not the private signing key (2026-08-23 security fix, see user-service's
 * JwtTokenProvider for the full rationale). The public key is parsed once at construction
 * time (from {@link JwtProperties}) and reused for every verification — no per-request key
 * parsing overhead, and no mutable state that would need cleanup.
 */
@Component
public class JwtTokenVerifier {

    private final PublicKey publicKey;

    public JwtTokenVerifier(JwtProperties jwtProperties) {
        this.publicKey = loadPublicKey(jwtProperties.publicKey());
    }

    /**
     * Verifies the token's RS256 signature against the configured public key and, if valid,
     * extracts its subject claim as the user id. Any failure (expired, malformed, wrong
     * signature, non-numeric subject) results in an empty result rather than a thrown
     * exception — the caller ({@link JwtAuthenticationFilter}) treats "empty" and "invalid"
     * identically (unauthenticated request), so there's no need to distinguish failure
     * reasons here.
     *
     * @param token the raw JWT string (without the {@code "Bearer "} prefix)
     * @return the token's subject as a user id, or {@link Optional#empty()} if the token is
     *         invalid/expired/unparseable
     */
    public Optional<Long> resolveUserId(String token) {
        try {
            Claims claims = Jwts.parser()
                    .verifyWith(publicKey)
                    .build()
                    .parseSignedClaims(token)
                    .getPayload();
            return Optional.of(Long.valueOf(claims.getSubject()));
        } catch (JwtException | IllegalArgumentException e) {
            return Optional.empty();
        }
    }

    /** Decodes the base64 X509 DER-encoded public key from configuration into a usable {@link PublicKey}, once at startup. */
    private static PublicKey loadPublicKey(String base64X509) {
        try {
            byte[] bytes = Base64.getDecoder().decode(base64X509);
            return KeyFactory.getInstance("RSA").generatePublic(new X509EncodedKeySpec(bytes));
        } catch (Exception e) {
            throw new IllegalStateException(
                    "JWT_PUBLIC_KEY không hợp lệ — phải là RSA public key dạng X509 DER, base64 1 dòng", e);
        }
    }
}
