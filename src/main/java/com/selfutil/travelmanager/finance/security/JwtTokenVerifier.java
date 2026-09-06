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
 * Verifies JWTs issued by user-service (resource-server role only — finance-service never issues
 * tokens). RS256 asymmetric verification — only holds the public key, not the private signing
 * key (2026-08-23 security fix, see user-service's JwtTokenProvider for the full rationale).
 */
@Component
public class JwtTokenVerifier {

    private final PublicKey publicKey;

    public JwtTokenVerifier(JwtProperties jwtProperties) {
        this.publicKey = loadPublicKey(jwtProperties.publicKey());
    }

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
