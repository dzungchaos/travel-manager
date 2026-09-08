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

/**
 * Service layer: plain CRUD and filtered search for transactions, called from {@code
 * TransactionController} — the endpoints the web-app's transaction list/form and the
 * mobile-app's online-CRUD fallback both use directly (as opposed to the offline batch path in
 * {@link SyncService}, which writes transactions through its own merge logic against the same
 * repository).
 */
@Service
public class TransactionService {

    private final MoneyTransactionRepository transactionRepository;
    private final CategoryService categoryService;

    /**
     * @param transactionRepository storage for transactions.
     * @param categoryService       used to validate a transaction's {@code categoryId} against
     *                              the "category kind must match transaction kind" rule; see
     *                              {@link #apply}.
     */
    public TransactionService(MoneyTransactionRepository transactionRepository, CategoryService categoryService) {
        this.transactionRepository = transactionRepository;
        this.categoryService = categoryService;
    }

    /**
     * Filtered, sorted list of the caller's transactions, called from {@code GET
     * /api/v1/finance/transactions?from=&to=&kind=&categoryId=}. Every filter is optional;
     * omitting all of them returns the user's full history.
     *
     * @param userId     authenticated user id; results are always scoped to this user, and
     *                   soft-deleted rows are always excluded (see {@link
     *                   TransactionSpecifications#ownedAndVisible}).
     * @param from       inclusive lower bound on {@code occurredAt}, or {@code null} for no lower
     *                   bound.
     * @param to         inclusive upper bound on {@code occurredAt}, or {@code null} for no upper
     *                   bound.
     * @param kind       restrict to income or expense entries, or {@code null} for both.
     * @param categoryId restrict to one category, or {@code null} for all categories.
     * @return matching transactions, newest {@code occurredAt} first.
     */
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

    /**
     * Creates a new transaction, called from {@code POST /api/v1/finance/transactions}.
     *
     * @param userId  authenticated user id; becomes the new row's owner.
     * @param request kind, amount, currency, and optional category/occurredAt/note.
     * @return the created transaction.
     * @throws InvalidTransactionException if {@code request.categoryId()} is set but is not a
     *                                      usable category for {@code request.kind()}; mapped to
     *                                      HTTP 400 by {@code GlobalExceptionHandler}.
     */
    @Transactional
    public TransactionResponse create(Long userId, TransactionRequest request) {
        MoneyTransaction transaction = new MoneyTransaction();
        transaction.setId(UUID.randomUUID());
        transaction.setUserId(userId);
        apply(userId, transaction, request);
        return TransactionResponse.from(transactionRepository.save(transaction));
    }

    /**
     * Updates an existing transaction, called from {@code PUT
     * /api/v1/finance/transactions/{id}}.
     *
     * @param userId        authenticated user id; the transaction must belong to this user.
     * @param transactionId id of the transaction to update.
     * @param request       new kind, amount, currency, and optional category/occurredAt/note.
     * @return the updated transaction.
     * @throws TransactionNotFoundException if no transaction with this id exists for this user
     *                                       (or it is already soft-deleted); mapped to HTTP 404.
     * @throws InvalidTransactionException  if {@code request.categoryId()} is set but is not a
     *                                       usable category for {@code request.kind()}; mapped to
     *                                       HTTP 400.
     */
    @Transactional
    public TransactionResponse update(Long userId, UUID transactionId, TransactionRequest request) {
        MoneyTransaction transaction = requireOwned(userId, transactionId);
        apply(userId, transaction, request);
        return TransactionResponse.from(transactionRepository.save(transaction));
    }

    /**
     * Soft-deletes a transaction, called from {@code DELETE
     * /api/v1/finance/transactions/{id}}, so the deletion can still be pushed to the user's other
     * devices on their next sync pull. Deleting an already-deleted transaction is a silent no-op
     * rather than an error, so a retried or out-of-order client call is harmless.
     *
     * @param userId        authenticated user id; the transaction must belong to this user.
     * @param transactionId id of the transaction to delete.
     * @throws TransactionNotFoundException if no transaction with this id exists for this user
     *                                       (or it is already soft-deleted); mapped to HTTP 404.
     */
    @Transactional
    public void delete(Long userId, UUID transactionId) {
        MoneyTransaction transaction = requireOwned(userId, transactionId);
        if (!transaction.isDeleted()) {
            transaction.setDeletedAt(Instant.now());
            transactionRepository.save(transaction);
        }
    }

    /**
     * @param userId        owner to scope the lookup to.
     * @param transactionId id of the transaction to fetch.
     * @return the transaction, guaranteed to belong to {@code userId} and not be soft-deleted.
     * @throws TransactionNotFoundException if no such live transaction exists for this user.
     */
    private MoneyTransaction requireOwned(Long userId, UUID transactionId) {
        return transactionRepository.findByIdAndUserId(transactionId, userId)
                .filter(transaction -> !transaction.isDeleted())
                .orElseThrow(() -> new TransactionNotFoundException("Không tìm thấy giao dịch"));
    }

    /**
     * Validates and copies request fields onto {@code transaction}, and bumps its sync watermark.
     *
     * @param userId      owner, used to scope the category-ownership check.
     * @param transaction the entity being created or updated (mutated in place).
     * @param request     the new kind/amount/currency/category/occurredAt/note.
     * @throws InvalidTransactionException if a non-null {@code request.categoryId()} does not
     *                                      resolve to a live category owned by {@code userId}
     *                                      whose kind matches {@code request.kind()} — catches
     *                                      both "not yours / doesn't exist" and the subtler
     *                                      "expense filed under an income category", which would
     *                                      otherwise corrupt every future breakdown.
     */
    private void apply(Long userId, MoneyTransaction transaction, TransactionRequest request) {
        if (request.categoryId() != null
                && !categoryService.isUsableCategory(userId, request.categoryId(), request.kind())) {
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
