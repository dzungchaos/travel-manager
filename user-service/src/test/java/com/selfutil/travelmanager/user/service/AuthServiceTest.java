package com.selfutil.travelmanager.user.service;

import com.selfutil.travelmanager.user.dto.request.LoginRequest;
import com.selfutil.travelmanager.user.dto.request.RegisterRequest;
import com.selfutil.travelmanager.user.dto.response.AuthResponse;
import com.selfutil.travelmanager.user.entity.User;
import com.selfutil.travelmanager.user.exception.DuplicatePhoneNumberException;
import com.selfutil.travelmanager.user.exception.InvalidCredentialsException;
import com.selfutil.travelmanager.user.repository.UserRepository;
import com.selfutil.travelmanager.user.security.JwtTokenProvider;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AuthServiceTest {

    private static final String PHONE = "0900000001";

    @Mock
    private UserRepository userRepository;
    @Mock
    private PasswordEncoder passwordEncoder;
    @Mock
    private JwtTokenProvider jwtTokenProvider;
    @Mock
    private TokenService tokenService;
    @Mock
    private TelegramNotifierService telegramNotifierService;

    private AuthService authService;

    @BeforeEach
    void setUp() {
        authService = new AuthService(userRepository, passwordEncoder, jwtTokenProvider, tokenService, telegramNotifierService);
    }

    @Test
    void register_savesHashedPasswordAndIssuesTokens() {
        when(userRepository.existsByPhoneNumber(PHONE)).thenReturn(false);
        when(passwordEncoder.encode("plain")).thenReturn("hashed");
        when(userRepository.save(any(User.class))).thenAnswer(invocation -> {
            User u = invocation.getArgument(0);
            u.setId(1L);
            return u;
        });
        when(jwtTokenProvider.generateAccessToken(1L, PHONE)).thenReturn("access-token");
        when(tokenService.issueRefreshToken(1L)).thenReturn("refresh-token");

        AuthResponse response = authService.register(new RegisterRequest(PHONE, "plain", "Alice"));

        assertThat(response.accessToken()).isEqualTo("access-token");
        assertThat(response.refreshToken()).isEqualTo("refresh-token");
        verify(passwordEncoder).encode("plain");
        verify(telegramNotifierService).notifyNewRegistration(PHONE, "Alice");
    }

    @Test
    void register_duplicatePhoneNumber_throwsWithoutSaving() {
        when(userRepository.existsByPhoneNumber(PHONE)).thenReturn(true);

        assertThatThrownBy(() -> authService.register(new RegisterRequest(PHONE, "plain", "Alice")))
                .isInstanceOf(DuplicatePhoneNumberException.class);

        verify(userRepository, never()).save(any());
    }

    @Test
    void login_correctPassword_issuesTokens() {
        User user = User.builder().id(1L).phoneNumber(PHONE).passwordHash("hashed").build();
        when(userRepository.findByPhoneNumber(PHONE)).thenReturn(Optional.of(user));
        when(passwordEncoder.matches("plain", "hashed")).thenReturn(true);
        when(jwtTokenProvider.generateAccessToken(1L, PHONE)).thenReturn("access-token");
        when(tokenService.issueRefreshToken(1L)).thenReturn("refresh-token");

        AuthResponse response = authService.login(new LoginRequest(PHONE, "plain"));

        assertThat(response.accessToken()).isEqualTo("access-token");
    }

    @Test
    void login_wrongPassword_throwsInvalidCredentials() {
        User user = User.builder().id(1L).phoneNumber(PHONE).passwordHash("hashed").build();
        when(userRepository.findByPhoneNumber(PHONE)).thenReturn(Optional.of(user));
        when(passwordEncoder.matches("wrong", "hashed")).thenReturn(false);

        assertThatThrownBy(() -> authService.login(new LoginRequest(PHONE, "wrong")))
                .isInstanceOf(InvalidCredentialsException.class);
    }

    @Test
    void login_unknownPhoneNumber_throwsInvalidCredentials() {
        when(userRepository.findByPhoneNumber(PHONE)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> authService.login(new LoginRequest(PHONE, "plain")))
                .isInstanceOf(InvalidCredentialsException.class);
    }

    @Test
    void refresh_rotatesToken_revokesOldAndIssuesNew() {
        User user = User.builder().id(1L).phoneNumber(PHONE).passwordHash("hashed").build();
        when(tokenService.resolveUserId("old-refresh")).thenReturn(1L);
        when(userRepository.findById(1L)).thenReturn(Optional.of(user));
        when(jwtTokenProvider.generateAccessToken(1L, PHONE)).thenReturn("new-access");
        when(tokenService.issueRefreshToken(1L)).thenReturn("new-refresh");

        AuthResponse response = authService.refresh("old-refresh");

        assertThat(response.accessToken()).isEqualTo("new-access");
        assertThat(response.refreshToken()).isEqualTo("new-refresh");
        verify(tokenService).revoke("old-refresh");
    }

    @Test
    void refresh_userNoLongerExists_throwsInvalidCredentials() {
        when(tokenService.resolveUserId("old-refresh")).thenReturn(99L);
        when(userRepository.findById(99L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> authService.refresh("old-refresh"))
                .isInstanceOf(InvalidCredentialsException.class);

        verify(tokenService, never()).revoke(anyString());
    }
}
