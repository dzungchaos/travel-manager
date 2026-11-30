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

    /** Supplies token lifetimes; the raw key material is decoded once into {@link #privateKey}/
     * {@link #publicKey} at construction and not re-read from here afterward. */
    private final JwtProperties jwtProperties;

    /** Decoded RSA private key, used only to sign new access tokens in {@link #generateAccessToken}. */
    private final PrivateKey privateKey;

    /** Decoded RSA public key, used only to verify tokens in {@link #resolveUserId}. */
    private final PublicKey publicKey;

    /**
     * Decodes both keys once at startup (fail-fast: an invalid key crashes the application
     * context immediately rather than surfacing as a runtime error on the first login attempt).
     *
     * @param jwtProperties bound from {@code jwt.*} config, see {@link JwtProperties}
     */
    public JwtTokenProvider(JwtProperties jwtProperties) {
        this.jwtProperties = jwtProperties;
        this.privateKey = loadPrivateKey(jwtProperties.privateKey());
        this.publicKey = loadPublicKey(jwtProperties.publicKey());
    }

    /**
     * Issues a new signed access token. Called by {@code AuthService.issueTokens} after
     * register/login/refresh.
     *
     * <p>Claims: {@code sub} = {@code userId} (stringified — this is what
     * {@link AuthenticatedUserId#resolve} and {@link #resolveUserId} read back), a custom
     * {@code phone} claim (informational only — not read anywhere on the verifying side today,
     * but included so a token payload is self-describing when inspected/decoded manually), plus
     * standard {@code iat}/{@code exp}. Signed with the RS256 private key, so only this service
     * can mint a token that {@code trip-service}/{@code gateway-service} will accept as valid.
     *
     * @param userId      the authenticated user's id, becomes the token's {@code sub} claim
     * @param phoneNumber the user's phone number, becomes the token's {@code phone} claim
     * @return the compact JWS string (header.payload.signature)
     */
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

    /**
     * Verifies a token's signature and expiry, and if valid, extracts the user id from its
     * {@code sub} claim. Called by {@link JwtAuthenticationFilter} on every request carrying a
     * bearer token.
     *
     * @param token the compact JWS string from the {@code Authorization: Bearer} header
     * @return the user id, or {@link Optional#empty()} if the token is malformed, expired, has
     *         an invalid signature, or its subject isn't parseable as a {@link Long} — every
     *         failure mode collapses to "not authenticated" rather than surfacing which one it
     *         was, since that distinction isn't useful to the caller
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
     * Decodes the configured base64 PKCS8 DER string into an RSA {@link PrivateKey}.
     *
     * @param base64Pkcs8 the {@code JWT_PRIVATE_KEY} env var value
     * @return the decoded private key
     * @throws IllegalStateException if the value is missing, not valid base64, or not a valid
     *                                PKCS8-encoded RSA key — thrown at startup, not per-request
     */
    private static PrivateKey loadPrivateKey(String base64Pkcs8) {
        try {
            byte[] bytes = Base64.getDecoder().decode(base64Pkcs8);
            return KeyFactory.getInstance("RSA").generatePrivate(new PKCS8EncodedKeySpec(bytes));
        } catch (Exception e) {
            throw new IllegalStateException(
                    "JWT_PRIVATE_KEY không hợp lệ — phải là RSA private key dạng PKCS8 DER, base64 1 dòng", e);
        }
    }

    /**
     * Decodes the configured base64 X509 DER string into an RSA {@link PublicKey}.
     *
     * @param base64X509 the {@code JWT_PUBLIC_KEY} env var value
     * @return the decoded public key
     * @throws IllegalStateException if the value is missing, not valid base64, or not a valid
     *                                X509-encoded RSA key — thrown at startup, not per-request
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
