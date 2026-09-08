package com.selfutil.travelmanager.user.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Binds the {@code telegram.*} configuration namespace (layer: config) used by the
 * forgot-password notification flow (docs/CLAUDE.md §5). Consumed by
 * {@link com.selfutil.travelmanager.user.service.TelegramNotifierService} (sending messages/
 * alerts) and {@link com.selfutil.travelmanager.user.service.TelegramUpdatePoller} (long-polling
 * for the admin's inline-button presses).
 *
 * @param botToken    {@code TELEGRAM_BOT_TOKEN} env var — the bot's API token, used as
 *                     {@code https://api.telegram.org/bot<token>/...}. May be left blank in a
 *                     bare local setup: every caller checks for a blank token first and no-ops
 *                     with a warning log instead of failing, so the rest of the app still works
 *                     without Telegram configured.
 * @param adminChatId {@code TELEGRAM_ADMIN_CHAT_ID} env var — the admin's personal Telegram
 *                     chat/user id, both the destination for {@code sendMessage} calls and the
 *                     only sender {@link com.selfutil.travelmanager.user.service.TelegramUpdatePoller}
 *                     trusts for inline-button callbacks (defense in depth — see that class's
 *                     Javadoc)
 */
@ConfigurationProperties(prefix = "telegram")
public record TelegramConfig(String botToken, String adminChatId) {
}
