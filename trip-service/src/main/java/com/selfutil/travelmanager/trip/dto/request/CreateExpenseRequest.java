package com.selfutil.travelmanager.trip.dto.request;

import com.selfutil.travelmanager.trip.entity.enums.ExpenseCategory;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

/**
 * Layer: dto/request. Body of {@code POST /api/v1/trips/{tripId}/expenses} (create-expense
 * flow, ExpenseForm in web-app / ExpenseFormScreen in mobile-app). {@code category},
 * {@code spentAt}, {@code splits}, {@code participantUserIds}, {@code placeId} and
 * {@code newPlace} are all optional — see trip-service/CLAUDE.md §5 for the fallback rules
 * {@code ExpenseService} applies to each. At most one of {@code placeId} / {@code newPlace}
 * should be set (whichever is non-null wins; both null means no place attached).
 *
 * @param title              what the expense was for; required, max 200 chars — also the
 *                           input to category auto-suggestion when {@code category} is omitted
 * @param amount             total expense amount; required, at least {@code 0.01}
 * @param currency           ISO 4217 currency code the expense was paid in; required, 3 letters
 * @param category           one of the 6 fixed categories; omit to let
 *                           {@code ExpenseCategorySuggestionService} guess from {@code title}
 *                           (falling back to {@code KHAC} if no keyword matches)
 * @param paidBy             user id of whoever paid; required, must be a current trip member
 * @param participantUserIds who to split the expense equally among, when {@code splits} is
 *                           empty/omitted; omit (or leave empty) to split equally among every
 *                           current trip member
 * @param splits             custom per-member share amounts; when non-empty, these are used
 *                           instead of an equal split and must sum exactly to {@code amount}
 * @param spentAt            when the expense actually happened; omit to default to "now"
 * @param placeId             id of an existing place to link this expense to
 * @param newPlace           details of a brand-new place to create and link (mutually
 *                           exclusive with {@code placeId} in practice, though not enforced
 *                           by validation)
 */
public record CreateExpenseRequest(
        @NotBlank @Size(max = 200) String title,
        @NotNull @DecimalMin("0.01") BigDecimal amount,
        @NotBlank @Pattern(regexp = "^[A-Za-z]{3}$") String currency,
        ExpenseCategory category,
        @NotNull Long paidBy,
        List<Long> participantUserIds,
        @Valid List<ExpenseSplitRequest> splits,
        Instant spentAt,
        Long placeId,
        @Valid CreatePlaceRequest newPlace) {
}
