package com.selfutil.travelmanager.trip.service;

import com.selfutil.travelmanager.trip.entity.enums.ExpenseCategory;
import com.selfutil.travelmanager.trip.util.CategoryKeywordMatcher;
import org.springframework.stereotype.Service;

/**
 * Layer: service. Thin service-layer wrapper around {@link CategoryKeywordMatcher} that
 * applies the final fallback rule: no keyword match becomes {@link ExpenseCategory#KHAC}.
 * Called by {@code ExpenseService#createExpense} only when the client omitted a category.
 */
@Service
public class ExpenseCategorySuggestionService {

    private final CategoryKeywordMatcher categoryKeywordMatcher;

    public ExpenseCategorySuggestionService(CategoryKeywordMatcher categoryKeywordMatcher) {
        this.categoryKeywordMatcher = categoryKeywordMatcher;
    }

    /**
     * @param expenseTitle the expense's title to guess a category from (e.g. "Đi Taxi ra sân bay")
     * @return the first matching category per {@code category-keywords.yml}, or
     *         {@link ExpenseCategory#KHAC} if nothing matches (or the title is blank/{@code null})
     */
    public ExpenseCategory suggest(String expenseTitle) {
        return categoryKeywordMatcher.match(expenseTitle).orElse(ExpenseCategory.KHAC);
    }
}
