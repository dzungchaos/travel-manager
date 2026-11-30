package com.selfutil.travelmanager.finance.dto.response;

import com.selfutil.travelmanager.finance.entity.MoneyTransaction;
import com.selfutil.travelmanager.finance.entity.enums.TransactionKind;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

/**
 * DTO layer: response shape for a transaction, returned by the plain CRUD/search endpoints
 * ({@code GET}/{@code POST}/{@code PUT /api/v1/finance/transactions}) and, unchanged, as the pull
 * half of {@code POST /api/v1/finance/sync}.
 *
 * @param id         transaction id.
 * @param kind       income or expense.
 * @param amount     the amount, always positive.
 * @param currency   currency code this amount is denominated in.
 * @param categoryId id of the category this entry is filed under, or {@code null} if
 *                   uncategorised.
 * @param occurredAt when the money actually moved.
 * @param note       free-text note, or {@code null}.
 * @param updatedAt  server-clock instant this row last changed; see {@link
 *                   CategoryResponse#updatedAt} for why the client must not echo this back as a
 *                   sync push's {@code updatedAt}.
 * @param deletedAt  non-null if this transaction has been deleted. Included so a {@code /sync}
 *                   response can tell a device that a transaction it still has locally was
 *                   deleted elsewhere; the plain CRUD search endpoint never returns deleted rows,
 *                   so this is always {@code null} there.
 */
public record TransactionResponse(
        UUID id,
        TransactionKind kind,
        BigDecimal amount,
        String currency,
        UUID categoryId,
        Instant occurredAt,
        String note,
        Instant updatedAt,
        Instant deletedAt) {

    /**
     * @param transaction the entity to convert.
     * @return the response DTO for {@code transaction}.
     */
    public static TransactionResponse from(MoneyTransaction transaction) {
        return new TransactionResponse(
                transaction.getId(),
                transaction.getKind(),
                transaction.getAmount(),
                transaction.getCurrency(),
                transaction.getCategoryId(),
                transaction.getOccurredAt(),
                transaction.getNote(),
                transaction.getUpdatedAt(),
                transaction.getDeletedAt());
    }
}
