package com.selfutil.travelmanager.user.security;

import com.selfutil.travelmanager.user.config.JwtProperties;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import org.springframework.stereotype.Component;

import java.security.KeyFactory;
import java.security.PrivateKey;
import java.security.PublicKey;
import java.security.spec.PKCS8EncodedKeySpec;
import java.security.spec.X509EncodedKeySpec;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.Date;
import java.util.Optional;

/**
 * Signs with RS256 (asymmetric) rather than the HS256/shared-secret scheme this replaced
 * (2026-08-23, security fix — docs/ARCHITECTURE.md §14). trip-service and gateway-service only
 * ever *verify* tokens, never issue them, so they now hold only the public key — a leak of
 * either of those (lower-value, more widely deployed than this service) no longer hands an
 * attacker the ability to forge tokens for arbitrary users, since forging requires the private
 * key, which only ever lives here.
 */
@Component
public class JwtTokenProvider {

    private final JwtProperties jwtProperties;
    private final PrivateKey privateKey;
    private final PublicKey publicKey;

    public JwtTokenProvider(JwtProperties jwtProperties) {
        this.jwtProperties = jwtProperties;
        this.privateKey = loadPrivateKey(jwtProperties.privateKey());
        this.publicKey = loadPublicKey(jwtProperties.publicKey());
    }

    public String generateAccessToken(Long userId, String phoneNumber) {
        Instant now = Instant.now();
        Instant expiry = now.plus(Duration.ofMinutes(jwtProperties.accessTokenExpirationMinutes()));

        return Jwts.builder()
                .subject(userId.toString())
                .claim("phone", phoneNumber)
                .issuedAt(Date.from(now))
                .expiration(Date.from(expiry))
                .signWith(privateKey, Jwts.SIG.RS256)
                .compact();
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

    private static PrivateKey loadPrivateKey(String base64Pkcs8) {
        try {
            byte[] bytes = Base64.getDecoder().decode(base64Pkcs8);
            return KeyFactory.getInstance("RSA").generatePrivate(new PKCS8EncodedKeySpec(bytes));
        } catch (Exception e) {
            throw new IllegalStateException(
                    "JWT_PRIVATE_KEY không hợp lệ — phải là RSA private key dạng PKCS8 DER, base64 1 dòng", e);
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
