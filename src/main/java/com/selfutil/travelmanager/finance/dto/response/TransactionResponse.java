package com.selfutil.travelmanager.finance.dto.response;

import com.selfutil.travelmanager.finance.entity.MoneyTransaction;
import com.selfutil.travelmanager.finance.entity.enums.TransactionKind;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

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
