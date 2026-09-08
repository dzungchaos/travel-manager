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
 * Security layer: verifies an access token's signature and expiry — nothing else. The gateway
 * does no business logic, just gatekeeping ({@code docs/CLAUDE.md} §4.1), so this class
 * deliberately does not decode/expose claims (user id, roles, etc.) to callers; it only answers
 * "is this token trustworthy and current".
 *
 * <p>RS256 asymmetric verification — this class only ever holds the public key, never the
 * private signing key that lives in user-service (2026-08-23 security fix, see user-service's
 * {@code JwtTokenProvider} for the full rationale). The public key is loaded once at construction
 * and reused for every subsequent verification — {@link PublicKey} is immutable and thread-safe,
 * so this component is safe to share as a singleton across concurrent requests.
 */
@Component
public class JwtValidator {

    private final PublicKey publicKey;

    /**
     * @param jwtProperties supplies the configured RS256 public key (see {@link JwtProperties});
     *                       decoded once here at construction time
     * @throws IllegalStateException if {@code jwtProperties.publicKey()} is missing, not valid
     *                                base64, or not a well-formed X.509-encoded RSA public key —
     *                                thrown from {@link #loadPublicKey}, which fails Spring
     *                                context startup fast rather than letting every request fail
     *                                individually
     */
    public JwtValidator(JwtProperties jwtProperties) {
        this.publicKey = loadPublicKey(jwtProperties.publicKey());
    }

    /**
     * Verifies an access token's RS256 signature against the configured public key and checks it
     * has not expired. Called by {@code JwtAuthGlobalFilter} for every request to a protected
     * route (i.e. any path {@code PublicRouteMatcher#isPublic} returns {@code false} for).
     *
     * <p>Does not check anything beyond signature + expiry — e.g. it does not check for a
     * revoked/blacklisted token, since this gateway does not maintain an access-token blacklist
     * (see README "Why no Redis/blacklist" for the rationale); revocation of long-lived sessions
     * is handled at the refresh-token layer in user-service instead.
     *
     * @param token the raw JWT string (without the {@code "Bearer "} prefix, already stripped by
     *              the caller)
     * @return {@code true} if the token's signature verifies against {@link #publicKey} and it is
     *         not expired; {@code false} for any other failure (bad signature, malformed token,
     *         expired, wrong algorithm) — deliberately collapsed to a single boolean since the
     *         caller only ever needs to decide 401-or-not, never the specific failure reason
     */
    public boolean isValid(String token) {
        try {
            Jwts.parser().verifyWith(publicKey).build().parseSignedClaims(token);
            return true;
        } catch (JwtException | IllegalArgumentException e) {
            return false;
        }
    }

    /**
     * Decodes the configured base64 string into an RSA {@link PublicKey}. Called once, from the
     * constructor, at application startup.
     *
     * @param base64X509 the RS256 public key as X.509 {@code SubjectPublicKeyInfo} DER bytes,
     *                    base64-encoded on a single line (see {@link JwtProperties#publicKey()})
     * @return the decoded RSA {@link PublicKey}
     * @throws IllegalStateException if {@code base64X509} is {@code null}, not valid base64, or
     *                                does not decode to a well-formed X.509 RSA public key —
     *                                wraps the underlying decoding exception with a message that
     *                                tells the operator exactly what shape the key must be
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
