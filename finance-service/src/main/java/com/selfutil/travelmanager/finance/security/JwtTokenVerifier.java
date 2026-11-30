package com.selfutil.travelmanager.finance.security;

import com.selfutil.travelmanager.finance.config.JwtProperties;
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
 * Security layer: verifies JWTs issued by user-service (resource-server role only —
 * finance-service never issues tokens). RS256 asymmetric verification — this class holds only
 * the public key, never the private signing key (2026-08-23 security fix; see user-service's
 * {@code JwtTokenProvider} for the full rationale). The {@link PublicKey} is parsed once at
 * construction and reused for every verification — no per-request allocation or I/O.
 */
@Component
public class JwtTokenVerifier {

    private final PublicKey publicKey;

    /**
     * @param jwtProperties supplies the base64-encoded X.509 public key to verify with.
     * @throws IllegalStateException if the configured key is not a valid base64-encoded X.509 RSA
     *                                public key — fails fast at startup rather than on the first
     *                                request.
     */
    public JwtTokenVerifier(JwtProperties jwtProperties) {
        this.publicKey = loadPublicKey(jwtProperties.publicKey());
    }

    /**
     * Verifies a bearer token's signature and extracts its subject claim as a user id.
     *
     * @param token the raw JWT (without the {@code "Bearer "} prefix).
     * @return the user id from the token's {@code sub} claim, or {@link Optional#empty()} if the
     * token's signature is invalid, it is expired/malformed, or its subject is not parseable as a
     * {@code Long}. Deliberately returns empty rather than throwing, so the caller ({@link
     * JwtAuthenticationFilter}) can treat every failure mode uniformly as "not authenticated".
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

    /**
     * @param base64X509 the configured public key, base64-encoded X.509 DER.
     * @return the decoded RSA public key.
     * @throws IllegalStateException if the value cannot be decoded/parsed as an RSA public key.
     */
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
