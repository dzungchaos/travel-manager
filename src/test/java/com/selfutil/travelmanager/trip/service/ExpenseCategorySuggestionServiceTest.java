package com.selfutil.travelmanager.trip.service;

import com.selfutil.travelmanager.trip.config.CategoryKeywordsProperties;
import com.selfutil.travelmanager.trip.entity.enums.ExpenseCategory;
import com.selfutil.travelmanager.trip.util.CategoryKeywordMatcher;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class ExpenseCategorySuggestionServiceTest {

    private ExpenseCategorySuggestionService service;

    @BeforeEach
    void setUp() {
        var properties = new CategoryKeywordsProperties(Map.of(
                "DI_LAI", List.of("taxi", "grab"),
                "NOI_O", List.of("khách sạn", "khach san", "homestay"),
                "AN_UONG", List.of("cà phê", "cafe")));
        service = new ExpenseCategorySuggestionService(new CategoryKeywordMatcher(properties));
    }

    @Test
    void suggest_matchesKeywordCaseInsensitively() {
        assertThat(service.suggest("Đi Taxi ra sân bay")).isEqualTo(ExpenseCategory.DI_LAI);
    }

    @Test
    void suggest_matchesVietnameseKeywordWithDiacritics() {
        assertThat(service.suggest("Đặt khách sạn 2 đêm")).isEqualTo(ExpenseCategory.NOI_O);
    }

    @Test
    void suggest_matchesUnaccentedVariant() {
        assertThat(service.suggest("thanh toan khach san")).isEqualTo(ExpenseCategory.NOI_O);
    }

    @Test
    void suggest_noKeywordMatch_fallsBackToKhac() {
        assertThat(service.suggest("Mua quà lưu niệm")).isEqualTo(ExpenseCategory.KHAC);
    }

    @Test
    void suggest_blankTitle_fallsBackToKhac() {
        assertThat(service.suggest("   ")).isEqualTo(ExpenseCategory.KHAC);
    }
}
