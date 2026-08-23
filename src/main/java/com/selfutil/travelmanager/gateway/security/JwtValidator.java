package com.selfutil.travelmanager.gateway.security;

import com.selfutil.travelmanager.gateway.config.JwtProperties;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import org.springframework.stereotype.Component;

import java.security.KeyFactory;
import java.security.PublicKey;
import java.security.spec.X509EncodedKeySpec;
import java.util.Base64;

/**
 * Verifies signature + expiry only — the gateway does no business logic, just gatekeeping.
 * RS256 asymmetric verification — only holds the public key, not the private signing key that
 * lives in user-service (2026-08-23 security fix, see user-service's JwtTokenProvider for the
 * full rationale).
 */
@Component
public class JwtValidator {

    private final PublicKey publicKey;

    public JwtValidator(JwtProperties jwtProperties) {
        this.publicKey = loadPublicKey(jwtProperties.publicKey());
    }

    public boolean isValid(String token) {
        try {
            Jwts.parser().verifyWith(publicKey).build().parseSignedClaims(token);
            return true;
        } catch (JwtException | IllegalArgumentException e) {
            return false;
        }
    }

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
