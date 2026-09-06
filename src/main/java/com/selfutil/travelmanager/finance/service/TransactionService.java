package com.selfutil.travelmanager.finance.service;

import com.selfutil.travelmanager.finance.dto.request.TransactionRequest;
import com.selfutil.travelmanager.finance.dto.response.TransactionResponse;
import com.selfutil.travelmanager.finance.entity.MoneyTransaction;
import com.selfutil.travelmanager.finance.entity.enums.TransactionKind;
import com.selfutil.travelmanager.finance.exception.InvalidTransactionException;
import com.selfutil.travelmanager.finance.exception.TransactionNotFoundException;
import com.selfutil.travelmanager.finance.repository.MoneyTransactionRepository;
import com.selfutil.travelmanager.finance.repository.TransactionSpecifications;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

@Service
public class TransactionService {

    private final MoneyTransactionRepository transactionRepository;
    private final CategoryService categoryService;

    public TransactionService(MoneyTransactionRepository transactionRepository, CategoryService categoryService) {
        this.transactionRepository = transactionRepository;
        this.categoryService = categoryService;
    }

    @Transactional(readOnly = true)
    public List<TransactionResponse> search(Long userId, Instant from, Instant to,
                                             TransactionKind kind, UUID categoryId) {
        return transactionRepository.findAll(
                        TransactionSpecifications.matching(userId, from, to, kind, categoryId),
                        Sort.by(Sort.Direction.DESC, "occurredAt"))
                .stream()
                .map(TransactionResponse::from)
                .toList();
    }

    @Transactional
    public TransactionResponse create(Long userId, TransactionRequest request) {
        MoneyTransaction transaction = new MoneyTransaction();
        transaction.setId(UUID.randomUUID());
        transaction.setUserId(userId);
        apply(userId, transaction, request);
        return TransactionResponse.from(transactionRepository.save(transaction));
    }

    @Transactional
    public TransactionResponse update(Long userId, UUID transactionId, TransactionRequest request) {
        MoneyTransaction transaction = requireOwned(userId, transactionId);
        apply(userId, transaction, request);
        return TransactionResponse.from(transactionRepository.save(transaction));
    }

    /** Soft delete so the deletion can still be pushed to the user's other devices. */
    @Transactional
    public void delete(Long userId, UUID transactionId) {
        MoneyTransaction transaction = requireOwned(userId, transactionId);
        if (!transaction.isDeleted()) {
            transaction.setDeletedAt(Instant.now());
            transactionRepository.save(transaction);
        }
    }

    private MoneyTransaction requireOwned(Long userId, UUID transactionId) {
        return transactionRepository.findByIdAndUserId(transactionId, userId)
                .filter(transaction -> !transaction.isDeleted())
                .orElseThrow(() -> new TransactionNotFoundException("Không tìm thấy giao dịch"));
    }

    private void apply(Long userId, MoneyTransaction transaction, TransactionRequest request) {
        if (request.categoryId() != null
                && !categoryService.isUsableCategory(userId, request.categoryId(), request.kind())) {
            // Catches both "not yours / doesn't exist" and the subtler "expense filed under an
            // income category", which would otherwise corrupt every future breakdown.
            throw new InvalidTransactionException("Danh mục không hợp lệ cho loại giao dịch này");
        }

        // See CategoryService.apply for why an online edit bumps clientUpdatedAt.
        transaction.setClientUpdatedAt(Instant.now());
        transaction.setKind(request.kind());
        transaction.setAmount(request.amount());
        transaction.setCurrency(request.currency().trim().toUpperCase());
        transaction.setCategoryId(request.categoryId());
        transaction.setOccurredAt(request.occurredAt() != null ? request.occurredAt() : Instant.now());
        transaction.setNote(request.note());
    }
}
