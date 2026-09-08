package com.selfutil.travelmanager.trip.util;

import com.selfutil.travelmanager.trip.config.CategoryKeywordsProperties;
import com.selfutil.travelmanager.trip.entity.enums.ExpenseCategory;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.util.Locale;
import java.util.Optional;

/**
 * Layer: util. Rule-based keyword matcher backing expense category auto-suggestion —
 * bảng từ khóa -> category (trip-service/CLAUDE.md §3). Reusable in isolation (pure function
 * of a title string plus the injected keyword table, no other service dependencies), which
 * is what keeps it independently unit-testable in
 * {@code ExpenseCategorySuggestionServiceTest} without needing a database or mocks.
 */
@Component
public class CategoryKeywordMatcher {

    private static final Logger log = LoggerFactory.getLogger(CategoryKeywordMatcher.class);

    private final CategoryKeywordsProperties properties;

    public CategoryKeywordMatcher(CategoryKeywordsProperties properties) {
        this.properties = properties;
    }

    /**
     * Called by {@code ExpenseCategorySuggestionService#suggest}. Case-insensitive substring
     * match: returns the first category (in the configured map's iteration order) whose
     * keyword list contains a keyword that appears anywhere in {@code title}. An entry in
     * {@code category-keywords.yml} whose key isn't a valid {@link ExpenseCategory} name is
     * logged as a warning and skipped, rather than failing the whole match — a typo in the
     * config file shouldn't break expense creation.
     *
     * @param title the expense title to search for a keyword match; {@code null}/blank always yields no match
     * @return the matched category, or {@link Optional#empty()} if no keyword matched (the
     *         caller falls back to {@link ExpenseCategory#KHAC})
     */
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
