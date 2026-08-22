package com.selfutil.travelmanager.trip.util;

import com.selfutil.travelmanager.trip.config.CategoryKeywordsProperties;
import com.selfutil.travelmanager.trip.entity.enums.ExpenseCategory;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.util.Locale;
import java.util.Optional;

@Component
public class CategoryKeywordMatcher {

    private static final Logger log = LoggerFactory.getLogger(CategoryKeywordMatcher.class);

    private final CategoryKeywordsProperties properties;

    public CategoryKeywordMatcher(CategoryKeywordsProperties properties) {
        this.properties = properties;
    }

    public Optional<ExpenseCategory> match(String title) {
        if (title == null || title.isBlank()) {
            return Optional.empty();
        }
        String needle = title.toLowerCase(Locale.ROOT);

        for (var entry : properties.keywords().entrySet()) {
            ExpenseCategory category;
            try {
                category = ExpenseCategory.valueOf(entry.getKey());
            } catch (IllegalArgumentException e) {
                log.warn("category-keywords.yml chứa category không hợp lệ: {}", entry.getKey());
                continue;
            }
            boolean matches = entry.getValue().stream()
                    .anyMatch(keyword -> needle.contains(keyword.toLowerCase(Locale.ROOT)));
            if (matches) {
                return Optional.of(category);
            }
        }
        return Optional.empty();
    }
}
