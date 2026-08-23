package com.selfutil.travelmanager.user.service;

import com.selfutil.travelmanager.user.config.TelegramConfig;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;

import java.net.http.HttpClient;
import java.time.Duration;
import java.util.Map;

@Service
public class TelegramNotifierService {

    private static final Logger log = LoggerFactory.getLogger(TelegramNotifierService.class);
    private static final String API_BASE_URL = "https://api.telegram.org";

    private final TelegramConfig telegramConfig;
    private final RestClient restClient;

    public TelegramNotifierService(TelegramConfig telegramConfig) {
        this.telegramConfig = telegramConfig;
        // Explicit timeout — sendMessage() is called synchronously from the request thread of
        // /register, /auth/forgot-password, and the admin-key filter; without a bound, a slow
        // or unresponsive Telegram API (e.g. a cold TLS handshake on the first-ever call) can
        // hang those endpoints far past what callers/Gateway expect, even though a failed
        // Telegram send is already treated as best-effort and never fails the request itself.
        HttpClient httpClient = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(5))
                .build();
        JdkClientHttpRequestFactory requestFactory = new JdkClientHttpRequestFactory(httpClient);
        requestFactory.setReadTimeout(Duration.ofSeconds(5));
        this.restClient = RestClient.builder().baseUrl(API_BASE_URL).requestFactory(requestFactory).build();
    }

    public void notifyPasswordResetRequest(String phoneNumber, String requestId) {
        String text = """
                🔑 Yêu cầu quên mật khẩu
                Số điện thoại: %s
                Thời điểm: %s
                Request ID: %s""".formatted(phoneNumber, java.time.Instant.now(), requestId);
        sendMessage(text, "reset request phone=" + phoneNumber);
    }

    public void notifyNewRegistration(String phoneNumber, String displayName) {
        String text = """
                🆕 Tài khoản mới đăng ký
                Tên hiển thị: %s
                Số điện thoại: %s
                Thời điểm: %s""".formatted(displayName, phoneNumber, java.time.Instant.now());
        sendMessage(text, "new registration phone=" + phoneNumber);
    }

    /**
     * X-Admin-Key is a single static secret with no rotation (docs/ARCHITECTURE.md §14) —
     * this is the compensating control: if it ever leaks and gets probed/guessed, the admin
     * finds out in real time instead of being silently exposed indefinitely.
     */
    public void notifyAdminKeyMismatch(String clientIp, String path) {
        String text = """
                ⚠️ Sai X-Admin-Key
                Endpoint: %s
                IP: %s
                Thời điểm: %s""".formatted(path, clientIp, java.time.Instant.now());
        sendMessage(text, "admin key mismatch from ip=" + clientIp);
    }

    private void sendMessage(String text, String logContext) {
        if (telegramConfig.botToken() == null || telegramConfig.botToken().isBlank()) {
            log.warn("TELEGRAM_BOT_TOKEN chưa cấu hình — bỏ qua thông báo Telegram ({})", logContext);
            return;
        }

        try {
            restClient.post()
                    .uri("/bot{token}/sendMessage", telegramConfig.botToken())
                    .body(Map.of(
                            "chat_id", telegramConfig.adminChatId(),
                            "text", text))
                    .retrieve()
                    .toBodilessEntity();
        } catch (Exception e) {
            log.error("Gửi thông báo Telegram thất bại ({})", logContext, e);
        }
    }
}
