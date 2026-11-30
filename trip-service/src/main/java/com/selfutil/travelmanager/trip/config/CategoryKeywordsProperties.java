package com.selfutil.travelmanager.trip.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.util.List;
import java.util.Map;

/**
 * Layer: config (dto). Binds the {@code category-keywords.*} configuration prefix, backed
 * by {@code category-keywords.yml} — kept as a separate resource file rather than hardcoded
 * so keywords can be edited without a rebuild (trip-service/CLAUDE.md §6). Read by
 * {@link com.selfutil.travelmanager.trip.util.CategoryKeywordMatcher}.
 *
 * @param keywords {@link com.selfutil.travelmanager.trip.entity.enums.ExpenseCategory} enum
 *                 name (e.g. {@code "DI_LAI"}) to the list of keywords that suggest it
 */
@ConfigurationProperties(prefix = "category-keywords")
public record CategoryKeywordsProperties(Map<String, List<String>> keywords) {

    /** Normalizes a missing {@code category-keywords} section (e.g. an incomplete test config) to an empty map instead of {@code null}, so {@link com.selfutil.travelmanager.trip.util.CategoryKeywordMatcher} never needs a null check. */
    public CategoryKeywordsProperties {
        keywords = keywords == null ? Map.of() : keywords;
    }
}
