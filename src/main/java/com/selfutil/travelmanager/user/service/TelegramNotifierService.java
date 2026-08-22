package com.selfutil.travelmanager.user.service;

import com.selfutil.travelmanager.user.config.TelegramConfig;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;

import java.util.Map;

@Service
public class TelegramNotifierService {

    private static final Logger log = LoggerFactory.getLogger(TelegramNotifierService.class);
    private static final String API_BASE_URL = "https://api.telegram.org";

    private final TelegramConfig telegramConfig;
    private final RestClient restClient;

    public TelegramNotifierService(TelegramConfig telegramConfig) {
        this.telegramConfig = telegramConfig;
        this.restClient = RestClient.builder().baseUrl(API_BASE_URL).build();
    }

    public void notifyPasswordResetRequest(String phoneNumber, String requestId) {
        if (telegramConfig.botToken() == null || telegramConfig.botToken().isBlank()) {
            log.warn("TELEGRAM_BOT_TOKEN chưa cấu hình — bỏ qua thông báo Telegram. " +
                    "Yêu cầu reset mật khẩu: phone={}, requestId={}", phoneNumber, requestId);
            return;
        }

        String text = """
                🔑 Yêu cầu quên mật khẩu
                Số điện thoại: %s
                Thời điểm: %s
                Request ID: %s""".formatted(phoneNumber, java.time.Instant.now(), requestId);

        try {
            restClient.post()
                    .uri("/bot{token}/sendMessage", telegramConfig.botToken())
                    .body(Map.of(
                            "chat_id", telegramConfig.adminChatId(),
                            "text", text))
                    .retrieve()
                    .toBodilessEntity();
        } catch (Exception e) {
            log.error("Gửi thông báo Telegram thất bại cho requestId={}", requestId, e);
        }
    }
}
