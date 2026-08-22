package com.selfutil.travelmanager.trip.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.util.List;
import java.util.Map;

/** Backed by category-keywords.yml — keys are ExpenseCategory enum names. */
@ConfigurationProperties(prefix = "category-keywords")
public record CategoryKeywordsProperties(Map<String, List<String>> keywords) {

    public CategoryKeywordsProperties {
        keywords = keywords == null ? Map.of() : keywords;
    }
}
