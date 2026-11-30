package com.selfutil.travelmanager.trip.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.redis.connection.RedisConnectionFactory;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.data.redis.serializer.StringRedisSerializer;

/**
 * Layer: config. Provides the {@link RedisTemplate} bean used by
 * {@code UserServiceClient} to cache resolved user profiles. Plain string
 * key/value serialization is used throughout (values are pre-serialized to JSON by the
 * caller via Jackson) rather than a generic object serializer, so cached values stay
 * human-readable when inspected directly in Redis.
 */
@Configuration
public class RedisConfig {

    /**
     * @param connectionFactory Spring Boot's auto-configured Redis connection (host/port
     *                          from {@code spring.data.redis.*} properties)
     * @return a {@link RedisTemplate} with string serialization for keys, values, and hash entries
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
