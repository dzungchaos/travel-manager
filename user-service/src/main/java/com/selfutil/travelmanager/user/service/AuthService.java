package com.selfutil.travelmanager.user.service;

import com.selfutil.travelmanager.user.dto.request.LoginRequest;
import com.selfutil.travelmanager.user.dto.request.RegisterRequest;
import com.selfutil.travelmanager.user.dto.response.AuthResponse;
import com.selfutil.travelmanager.user.entity.User;
import com.selfutil.travelmanager.user.exception.DuplicatePhoneNumberException;
import com.selfutil.travelmanager.user.exception.InvalidCredentialsException;
import com.selfutil.travelmanager.user.repository.UserRepository;
import com.selfutil.travelmanager.user.security.JwtTokenProvider;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Business-logic service (layer: service) for account creation, login, and JWT/refresh-token
 * lifecycle. Backs {@link com.selfutil.travelmanager.user.controller.AuthController}.
 * Does not itself talk to Redis or sign JWTs — those are delegated to {@link TokenService} and
 * {@link JwtTokenProvider} respectively, keeping this class focused on the auth business rules
 * (duplicate-phone check, credential verification, token rotation on refresh).
 */
@Service
public class AuthService {

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtTokenProvider jwtTokenProvider;
    private final TokenService tokenService;
    private final TelegramNotifierService telegramNotifierService;

    public AuthService(UserRepository userRepository,
                        PasswordEncoder passwordEncoder,
                        JwtTokenProvider jwtTokenProvider,
                        TokenService tokenService,
                        TelegramNotifierService telegramNotifierService) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.jwtTokenProvider = jwtTokenProvider;
        this.tokenService = tokenService;
        this.telegramNotifierService = telegramNotifierService;
    }

    /**
     * Creates a new account and immediately logs it in. Called by
     * {@code AuthController.register} on {@code POST /api/v1/auth/register}.
     *
     * <p>Algorithm: reject if the phone number is already registered; otherwise hash the
     * password with BCrypt ({@link PasswordEncoder#encode}), persist the new {@link User} row,
     * fire a best-effort Telegram notification to the admin ({@link
     * TelegramNotifierService#notifyNewRegistration} — failure here never fails registration,
     * see that method's Javadoc), and finally issue a fresh access/refresh token pair exactly as
     * login would.
     *
     * @param request validated registration input (phone number, password, display name)
     * @return a new {@link AuthResponse} for the newly created account
     * @throws DuplicatePhoneNumberException if the phone number is already registered
     */
    @Transactional
    public AuthResponse register(RegisterRequest request) {
        if (userRepository.existsByPhoneNumber(request.phoneNumber())) {
            throw new DuplicatePhoneNumberException("Số điện thoại đã được đăng ký");
        }

        User user = User.builder()
                .phoneNumber(request.phoneNumber())
                .passwordHash(passwordEncoder.encode(request.password()))
                .displayName(request.displayName())
                .build();
        user = userRepository.save(user);

        telegramNotifierService.notifyNewRegistration(user.getPhoneNumber(), user.getDisplayName());
        return issueTokens(user);
    }

    /**
     * Authenticates by phone number + password. Called by {@code AuthController.login} on
     * {@code POST /api/v1/auth/login}.
     *
     * <p>Both failure modes below (unknown phone number, wrong password) throw the exact same
     * exception with the exact same message, so a client — or an attacker scripting login
     * attempts — cannot tell which registered phone numbers exist from the response alone.
     *
     * @param request phone number + plain-text password to verify
     * @return a new {@link AuthResponse} for the authenticated account
     * @throws InvalidCredentialsException if the phone number is unknown or the password
     *                                       doesn't match the stored hash
     */
    @Transactional(readOnly = true)
    public AuthResponse login(LoginRequest request) {
        User user = userRepository.findByPhoneNumber(request.phoneNumber())
                .orElseThrow(() -> new InvalidCredentialsException("Số điện thoại hoặc mật khẩu không đúng"));

        if (!passwordEncoder.matches(request.password(), user.getPasswordHash())) {
            throw new InvalidCredentialsException("Số điện thoại hoặc mật khẩu không đúng");
        }

        return issueTokens(user);
    }

    /**
     * Exchanges a valid refresh token for a new access/refresh token pair. Called by
     * {@code AuthController.refresh} on {@code POST /api/v1/auth/refresh}.
     *
     * <p>Algorithm (rotation): resolve the owning user id from Redis via
     * {@link TokenService#resolveUserId} (throws if the token is unknown/expired), load that
     * user, immediately revoke the presented refresh token ({@link TokenService#revoke}) — so it
     * cannot be replayed even if intercepted — and only then issue a brand new pair. If the
     * revoke happened after issuing instead, a caller replaying the same request twice in quick
     * succession could momentarily obtain two valid token pairs from one refresh token.
     *
     * @param refreshToken the refresh token presented by the client (already resolved from
     *                      cookie or body by {@code AuthController})
     * @return a new {@link AuthResponse}
     * @throws com.selfutil.travelmanager.user.exception.InvalidTokenException if the token is
     *         unknown, expired, or already revoked (thrown by {@link TokenService#resolveUserId})
     * @throws InvalidCredentialsException if the token's user id no longer corresponds to any
     *                                       user (account deleted after the token was issued —
     *                                       not currently reachable since this app has no
     *                                       account-deletion endpoint, but guarded defensively)
     */
    @Transactional(readOnly = true)
    public AuthResponse refresh(String refreshToken) {
        Long userId = tokenService.resolveUserId(refreshToken);
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new InvalidCredentialsException("Người dùng không còn tồn tại"));

        // Rotate: invalidate the used refresh token before issuing a new pair.
        tokenService.revoke(refreshToken);
        return issueTokens(user);
    }

    /**
     * Revokes a refresh token on logout. Called by {@code AuthController.logout} on
     * {@code POST /api/v1/auth/logout}.
     *
     * <p>Best-effort: revoking a refresh token that's already invalid/expired/unknown is a no-op
     * in {@link TokenService#revoke}, not an error — logout should always "succeed" from the
     * client's view.
     *
     * @param refreshToken the refresh token to revoke
     */
    public void logout(String refreshToken) {
        tokenService.revoke(refreshToken);
    }

    /**
     * Issues a fresh access token (signed JWT, {@link JwtTokenProvider}) and refresh token
     * (opaque, Redis-backed, {@link TokenService}) for the given user. Shared by
     * {@link #register}, {@link #login}, and {@link #refresh} — the one place that assembles an
     * {@link AuthResponse}.
     *
     * @param user the authenticated user to issue tokens for
     * @return the new token pair
     */
    private AuthResponse issueTokens(User user) {
        String accessToken = jwtTokenProvider.generateAccessToken(user.getId(), user.getPhoneNumber());
        String refreshToken = tokenService.issueRefreshToken(user.getId());
        return new AuthResponse(accessToken, refreshToken);
    }
}
