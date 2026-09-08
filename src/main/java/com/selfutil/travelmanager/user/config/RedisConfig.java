package com.selfutil.travelmanager.user.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.redis.connection.RedisConnectionFactory;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.data.redis.serializer.StringRedisSerializer;

/**
 * Spring configuration (layer: config) providing the single shared {@link RedisTemplate} bean
 * used across the app — refresh tokens ({@code TokenService}), password-reset requests
 * ({@code PasswordResetService}), and rate-limit counters ({@code RateLimitFilter}). All three
 * share one Redis instance/connection pool, distinguished only by key prefix, since this app's
 * scale (&lt;50 users) doesn't warrant separate Redis databases or connection factories per
 * concern.
 */
@Configuration
public class RedisConfig {

    /**
     * Builds a plain-{@link String} key/value {@code RedisTemplate} — every value this app
     * stores in Redis (refresh tokens, reset-request fields, rate-limit counters) is already a
     * string or a simple number rendered as one, so no JSON/binary serializer is needed; using
     * {@link StringRedisSerializer} everywhere also keeps the data human-readable via
     * {@code redis-cli} for local debugging.
     *
     * @param connectionFactory the Redis connection factory Spring Boot autoconfigures from
     *                          {@code spring.data.redis.*} properties
     * @return a fully initialized {@code RedisTemplate<String, String>} bean
     */
    @Bean
    public RedisTemplate<String, String> redisTemplate(RedisConnectionFactory connectionFactory) {
        RedisTemplate<String, String> template = new RedisTemplate<>();
        template.setConnectionFactory(connectionFactory);
        template.setKeySerializer(new StringRedisSerializer());
        template.setValueSerializer(new StringRedisSerializer());
        template.setHashKeySerializer(new StringRedisSerializer());
        template.setHashValueSerializer(new StringRedisSerializer());
        template.afterPropertiesSet();
        return template;
    }
}
