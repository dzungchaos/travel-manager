package com.selfutil.travelmanager.user.util;

import java.security.SecureRandom;

/**
 * Generates random plain-text passwords for the admin password-reset flow (see
 * {@code PasswordResetService.resetPassword}) — a stateless utility with no Spring/domain
 * dependency, so it stays trivially reusable in another project if ever needed.
 */
public final class RandomPasswordGenerator {

    /**
     * Alphabet the generated password is drawn from — uppercase/lowercase letters and digits,
     * deliberately excluding characters that are easy to visually confuse when the admin reads
     * them off a Telegram message and relays them verbally/by text to the user: {@code 0/O},
     * {@code 1/I/l}. Also excludes any symbol/punctuation, so the password is safe to paste
     * as-is anywhere without escaping concerns.
     */
    private static final String CHARS =
            "ABCDEFGHJKLMNPQRSTUVWXYZabcdefghijkmnpqrstuvwxyz23456789";

    /** Length used by the no-arg {@link #generate()} — comfortably above this app's own minimum
     * password length (6, see {@code RegisterRequest}), so an admin-reset password is never
     * weaker than a self-chosen one. */
    private static final int DEFAULT_LENGTH = 12;

    /** Cryptographically secure RNG — a password generator must not use {@link java.util.Random}. */
    private static final SecureRandom RANDOM = new SecureRandom();

    private RandomPasswordGenerator() {
    }

    /**
     * @return a new random password of {@link #DEFAULT_LENGTH} characters
     */
    public static String generate() {
        return generate(DEFAULT_LENGTH);
    }

    /**
     * Generates a random password by drawing {@code length} independent, uniformly random
     * characters from {@link #CHARS} (simple rejection-free sampling — each position is an
     * independent {@code SecureRandom.nextInt(CHARS.length())} pick, so the same character may
     * repeat within one password).
     *
     * @param length number of characters to generate; must be positive (not validated — this is
     *               an internal utility with a single, trusted call site using a fixed constant)
     * @return the generated password
     */
    public static String generate(int length) {
        StringBuilder sb = new StringBuilder(length);
        for (int i = 0; i < length; i++) {
            sb.append(CHARS.charAt(RANDOM.nextInt(CHARS.length())));
        }
        return sb.toString();
    }
}
