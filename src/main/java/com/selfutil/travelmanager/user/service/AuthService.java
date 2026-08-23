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

    @Transactional(readOnly = true)
    public AuthResponse login(LoginRequest request) {
        User user = userRepository.findByPhoneNumber(request.phoneNumber())
                .orElseThrow(() -> new InvalidCredentialsException("Số điện thoại hoặc mật khẩu không đúng"));

        if (!passwordEncoder.matches(request.password(), user.getPasswordHash())) {
            throw new InvalidCredentialsException("Số điện thoại hoặc mật khẩu không đúng");
        }

        return issueTokens(user);
    }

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
     * Best-effort: revoking a refresh token that's already invalid/expired/unknown is a no-op
     * in TokenService, not an error — logout should always "succeed" from the client's view.
     */
    public void logout(String refreshToken) {
        tokenService.revoke(refreshToken);
    }

    private AuthResponse issueTokens(User user) {
        String accessToken = jwtTokenProvider.generateAccessToken(user.getId(), user.getPhoneNumber());
        String refreshToken = tokenService.issueRefreshToken(user.getId());
        return new AuthResponse(accessToken, refreshToken);
    }
}
