package com.selfutil.travelmanager.finance.service;

import com.selfutil.travelmanager.finance.dto.request.SyncRequest;
import com.selfutil.travelmanager.finance.dto.response.CategoryResponse;
import com.selfutil.travelmanager.finance.dto.response.SyncResponse;
import com.selfutil.travelmanager.finance.dto.response.TransactionResponse;
import com.selfutil.travelmanager.finance.entity.Category;
import com.selfutil.travelmanager.finance.entity.MoneyTransaction;
import com.selfutil.travelmanager.finance.entity.SyncableEntity;
import com.selfutil.travelmanager.finance.repository.CategoryRepository;
import com.selfutil.travelmanager.finance.repository.MoneyTransactionRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Function;
import java.util.function.Supplier;

/**
 * The offline sync engine: merges what a device changed while disconnected, then reports back
 * everything the account has seen since that device's last successful sync.
 *
 * Conflict rule is last-write-wins on `updatedAt`. That is the right trade-off here and not
 * merely the easy one: these rows belong to a single user, so a genuine conflict needs the same
 * person editing the same entry on two devices while at least one is offline. Anything fancier
 * (per-field merge, vector clocks) would add real complexity to make a rare case marginally
 * better, and would still need a human to resolve ties.
 *
 * The whole exchange runs in one transaction so a device can never observe a half-applied batch.
 */
@Service
public class SyncService {

    private static final Logger log = LoggerFactory.getLogger(SyncService.class);

    /** Guards against a client (or a bug) pushing an unbounded batch in a single request. */
    static final int MAX_CHANGES_PER_REQUEST = 1000;

    private final CategoryRepository categoryRepository;
    private final MoneyTransactionRepository transactionRepository;

    public SyncService(CategoryRepository categoryRepository, MoneyTransactionRepository transactionRepository) {
        this.categoryRepository = categoryRepository;
        this.transactionRepository = transactionRepository;
    }

    @Transactional
    public SyncResponse sync(Long userId, SyncRequest request) {
        int pushed = request.categories().size() + request.transactions().size();
        if (pushed > MAX_CHANGES_PER_REQUEST) {
            throw new IllegalArgumentException(
                    "Quá nhiều thay đổi trong 1 lần đồng bộ (tối đa " + MAX_CHANGES_PER_REQUEST + ")");
        }

        applyCategoryChanges(userId, request.categories());
        applyTransactionChanges(userId, request.transactions());

        // Stamp the watermark BEFORE reading, never after. Taken after, a row written by another
        // device in the gap between the read and the stamp would be skipped forever; taken before,
        // the worst case is re-sending a row the client already has, which the merge handles
        // idempotently. Also read after the push so rows this client just sent come back — that's
        // how it learns the server's version when its own write lost the last-write-wins check.
        Instant syncedAt = Instant.now();
        Instant since = request.lastSyncedAt() != null ? request.lastSyncedAt() : Instant.EPOCH;

        List<CategoryResponse> categories = categoryRepository
                .findByUserIdAndUpdatedAtGreaterThan(userId, since).stream()
                .map(CategoryResponse::from)
                .toList();
        List<TransactionResponse> transactions = transactionRepository
                .findByUserIdAndUpdatedAtGreaterThan(userId, since).stream()
                .map(TransactionResponse::from)
                .toList();

        log.info("Sync user={} pushed={} pulled={} categories + {} transactions",
                userId, pushed, categories.size(), transactions.size());

        return new SyncResponse(syncedAt, categories, transactions);
    }

    private void applyCategoryChanges(Long userId, List<SyncRequest.CategoryChange> changes) {
        for (SyncRequest.CategoryChange change : changes) {
            merge(userId, change.id(), change.updatedAt(), change.deletedAt(),
                    () -> categoryRepository.findByIdAndUserId(change.id(), userId),
                    Category::new,
                    category -> {
                        category.setName(change.name());
                        category.setKind(change.kind());
                        category.setIcon(change.icon());
                    },
                    categoryRepository::save);
        }
    }

    private void applyTransactionChanges(Long userId, List<SyncRequest.TransactionChange> changes) {
        for (SyncRequest.TransactionChange change : changes) {
            merge(userId, change.id(), change.updatedAt(), change.deletedAt(),
                    () -> transactionRepository.findByIdAndUserId(change.id(), userId),
                    MoneyTransaction::new,
                    transaction -> {
                        transaction.setKind(change.kind());
                        transaction.setAmount(change.amount());
                        transaction.setCurrency(change.currency());
                        transaction.setCategoryId(change.categoryId());
                        transaction.setOccurredAt(change.occurredAt());
                        transaction.setNote(change.note());
                    },
                    transactionRepository::save);
        }
    }

    /**
     * The one merge rule, shared by both entity types (hence SyncableEntity): insert when the row
     * is new, overwrite when the client's edit is strictly newer than the edit the stored row came
     * from, and otherwise keep the server's — the client picks up the winning version from the
     * pull half of this same response.
     *
     * Note the comparison is client-clock vs client-clock (`clientUpdatedAt`), never against the
     * server's `updatedAt`: mixing the two would make "who edited last" depend on how long a
     * device happened to stay offline before syncing.
     */
    private <T extends SyncableEntity> void merge(Long userId,
                                                    UUID id,
                                                    Instant clientUpdatedAt,
                                                    Instant clientDeletedAt,
                                                    Supplier<Optional<T>> finder,
                                                    Supplier<T> factory,
                                                    java.util.function.Consumer<T> applyFields,
                                                    Function<T, T> saver) {
        Optional<T> existing = finder.get();

        if (existing.isPresent() && !clientUpdatedAt.isAfter(existing.get().getClientUpdatedAt())) {
            return; // Server's copy wins; nothing to write.
        }

        T entity = existing.orElseGet(() -> {
            T created = factory.get();
            created.setId(id);
            created.setUserId(userId);
            created.setCreatedAt(clientUpdatedAt);
            return created;
        });

        applyFields.accept(entity);
        entity.setDeletedAt(clientDeletedAt);
        entity.setClientUpdatedAt(clientUpdatedAt);
        // `updatedAt` is deliberately left to the entity's @PrePersist/@PreUpdate callbacks so it
        // records when the SERVER accepted this change — that is the watermark other devices pull
        // against, and it must move forward monotonically no matter what a device's clock says.
        saver.apply(entity);
    }
}
