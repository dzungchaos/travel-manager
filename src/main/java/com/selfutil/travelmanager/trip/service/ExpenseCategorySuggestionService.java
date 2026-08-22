package com.selfutil.travelmanager.trip.service;

import com.selfutil.travelmanager.trip.entity.enums.ExpenseCategory;
import com.selfutil.travelmanager.trip.util.CategoryKeywordMatcher;
import org.springframework.stereotype.Service;

@Service
public class ExpenseCategorySuggestionService {

    private final CategoryKeywordMatcher categoryKeywordMatcher;

    public ExpenseCategorySuggestionService(CategoryKeywordMatcher categoryKeywordMatcher) {
        this.categoryKeywordMatcher = categoryKeywordMatcher;
    }

    public ExpenseCategory suggest(String expenseTitle) {
        return categoryKeywordMatcher.match(expenseTitle).orElse(ExpenseCategory.KHAC);
    }
}
