package com.selfutil.travelmanager.finance.service;

import com.selfutil.travelmanager.finance.dto.request.SyncRequest;
import com.selfutil.travelmanager.finance.dto.response.CategoryResponse;
import com.selfutil.travelmanager.finance.dto.response.SyncResponse;
import com.selfutil.travelmanager.finance.dto.response.TransactionResponse;
import com.selfutil.travelmanager.finance.entity.Category;
import com.selfutil.travelmanager.finance.entity.MoneyTransaction;
import com.selfutil.travelmanager.finance.entity.SyncableEntity;
import com.selfutil.travelmanager.finance.entity.enums.TransactionKind;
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
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Supplier;

/**
 * Service layer: the offline sync engine behind {@code POST /api/v1/finance/sync}. In one call it
 * merges what a device changed while disconnected ("push"), then reports back everything the
 * account has seen since that device's last successful sync ("pull"). Called only by the
 * mobile-app's {@code financeSyncService} — see {@code SyncController} and this repo's
 * {@code README.md} for how the two client types (mobile vs. web) differ in which endpoints they
 * use for the same underlying data.
 *
 * <h2>Conflict resolution</h2>
 * <p>The rule is last-write-wins, compared on {@link SyncableEntity#getClientUpdatedAt()} — the
 * device clock, never {@link SyncableEntity#getUpdatedAt()} the server clock (see {@link
 * SyncableEntity} for exactly why those two must never be conflated). This is the right
 * trade-off here, not merely the easy one: every row belongs to exactly one user, so a genuine
 * conflict only arises when that same person edits the same entry on two devices while at least
 * one of them is offline — a narrow case. A fancier scheme (per-field merge, vector clocks) would
 * add real, ongoing complexity to make that rare case only marginally better, and would still
 * need a human to resolve a true tie.
 *
 * <h2>Transaction boundary</h2>
 * <p>The whole exchange — push, then pull — runs in one {@code @Transactional} method, so a
 * device can never observe a half-applied batch (e.g. some pushed rows merged but not others, or
 * pulled data computed against a partially-merged state).
 */
@Service
public class SyncService {

    private static final Logger log = LoggerFactory.getLogger(SyncService.class);

    /** Guards against a client (or a bug) pushing an unbounded batch — categories plus
     * transactions combined — in a single request. Package-private so {@code SyncServiceTest} can
     * reference it directly instead of hard-coding the limit in two places. */
    static final int MAX_CHANGES_PER_REQUEST = 1000;

    private final CategoryRepository categoryRepository;
    private final MoneyTransactionRepository transactionRepository;
    private final CategoryService categoryService;

    /**
     * @param categoryRepository    used both to merge pushed category changes and to read the
     *                              delta-pull result for categories.
     * @param transactionRepository used both to merge pushed transaction changes and to read the
     *                              delta-pull result for transactions.
     * @param categoryService       used to validate a pushed transaction's {@code categoryId}
     *                              against the same "category kind must match transaction kind"
     *                              rule the online CRUD path enforces — see {@link
     *                              #applyTransactionChanges}.
     */
    public SyncService(CategoryRepository categoryRepository, MoneyTransactionRepository transactionRepository,
                        CategoryService categoryService) {
        this.categoryRepository = categoryRepository;
        this.transactionRepository = transactionRepository;
        this.categoryService = categoryService;
    }

    /**
     * Runs one full sync round-trip for {@code userId}: validates the batch size, merges every
     * pushed category and transaction change, then reads back everything changed since {@code
     * request.lastSyncedAt()} (including the rows just pushed, so the client learns the server's
     * resulting version of anything it lost a conflict on).
     *
     * <p>Order of operations matters: categories are merged before transactions, so a transaction
     * pushed in the same batch as the category it references can already see that category when
     * later validation needs it (see {@link #applyTransactionChanges}). The watermark for the
     * pull half is captured as {@code Instant.now()} <b>before</b> the pull queries run, not
     * after — taken after, a row written by another device in the gap between the read and the
     * stamp would be skipped forever (the client would save a watermark past it and never ask for
     * it again); taken before, the worst case is re-sending a row the client already has, which
     * the merge in {@link #merge} handles idempotently (a re-applied identical value is a no-op
     * in every field that matters).
     *
     * @param userId  authenticated user id (JWT subject) — every row read or written is scoped to
     *                this id.
     * @param request push payload (pending local changes plus the watermark from the last
     *                successful sync) and implicitly the pull request (everything after that
     *                watermark).
     * @return the merged pull result plus the new watermark ({@code syncedAt}) the client must
     * persist and send back as {@code lastSyncedAt} on its next sync.
     * @throws IllegalArgumentException if the combined number of pushed category and transaction
     *                                  changes exceeds {@link #MAX_CHANGES_PER_REQUEST}; mapped to
     *                                  HTTP 400 by {@code GlobalExceptionHandler}.
     */
    @Transactional
    public SyncResponse sync(Long userId, SyncRequest request) {
        int pushed = request.categories().size() + request.transactions().size();
        if (pushed > MAX_CHANGES_PER_REQUEST) {
            throw new IllegalArgumentException(
                    "Quá nhiều thay đổi trong 1 lần đồng bộ (tối đa " + MAX_CHANGES_PER_REQUEST + ")");
        }

        // A mobile-only user (never opens web-app, never calls the plain CRUD endpoints) would
        // otherwise never get the starter category set — this sync path used to read the
        // repository directly and bypass CategoryService.listCategories entirely, where the
        // seeding used to live. Must happen before the pull query below so a brand-new device's
        // very first sync already sees the defaults it just seeded.
        categoryService.ensureDefaultCategoriesSeeded(userId);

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

    /**
     * Merges every pushed category change via the shared {@link #merge} algorithm, applying the
     * category-specific fields (name/kind/icon) to the winning entity.
     *
     * @param userId  owner these changes belong to.
     * @param changes one entry per category the device created, edited, or deleted while it was
     *                queued locally.
     */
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

    /**
     * Merges every pushed transaction change via the shared {@link #merge} algorithm, applying
     * the transaction-specific fields to the winning entity.
     *
     * <p>Unlike the online CRUD path ({@code TransactionService#apply}), an invalid or
     * kind-mismatched {@code categoryId} is not rejected outright here: rejecting one bad entry
     * would fail the entire batch under the single sync transaction, taking down every other
     * legitimate change pushed alongside it. Instead the reference is silently downgraded to
     * "uncategorised" ({@code null}) — consistent with how a dangling category id (one the sync
     * batch has not delivered yet) is already tolerated by the schema (see the V1 migration) and
     * resolved to "uncategorised" at read time by {@code SummaryService}. The category-kind
     * mismatch case is exactly what backend validation exists to prevent per this service's own
     * design (see {@code docs/ARCHITECTURE.md} §16.2 and {@code CategoryService#isUsableCategory});
     * this keeps that guarantee true for the sync path too, without which a malformed or
     * out-of-date client could silently corrupt income/expense reports.
     *
     * @param userId  owner these changes belong to.
     * @param changes one entry per transaction the device created, edited, or deleted while it
     *                was queued locally.
     */
    private void applyTransactionChanges(Long userId, List<SyncRequest.TransactionChange> changes) {
        for (SyncRequest.TransactionChange change : changes) {
            merge(userId, change.id(), change.updatedAt(), change.deletedAt(),
                    () -> transactionRepository.findByIdAndUserId(change.id(), userId),
                    MoneyTransaction::new,
                    transaction -> {
                        transaction.setKind(change.kind());
                        transaction.setAmount(change.amount());
                        transaction.setCurrency(change.currency());
                        transaction.setCategoryId(resolveCategoryId(userId, change.categoryId(), change.kind()));
                        transaction.setOccurredAt(change.occurredAt());
                        transaction.setNote(change.note());
                    },
                    transactionRepository::save);
        }
    }

    /**
     * Downgrades a pushed {@code categoryId} to {@code null} ("uncategorised") unless it points
     * at a live category owned by {@code userId} whose kind matches {@code kind}. See {@link
     * #applyTransactionChanges} for why this is a silent downgrade rather than a rejected request.
     *
     * @param userId     owner to scope the category lookup to.
     * @param categoryId the id pushed by the client, or {@code null} for "no category".
     * @param kind       the transaction's own kind, which the category's kind must match.
     * @return {@code categoryId} unchanged if it is usable, otherwise {@code null}.
     */
    private UUID resolveCategoryId(Long userId, UUID categoryId, TransactionKind kind) {
        if (categoryId == null) {
            return null;
        }
        return categoryService.isUsableCategory(userId, categoryId, kind) ? categoryId : null;
    }

    /**
     * The one merge rule, shared by both entity types via the generic bound on {@link
     * SyncableEntity} — insert when the row is new, overwrite when the client's edit is strictly
     * newer than the edit the stored row came from, and otherwise keep the server's copy (the
     * client picks up the winning version from the pull half of this same response).
     *
     * <p>Note the comparison is client-clock vs. client-clock ({@code clientUpdatedAt}), never
     * against the server's {@code updatedAt}: mixing the two would make "who edited last" depend
     * on how long a device happened to stay offline before syncing, rather than on when the edits
     * actually happened.
     *
     * @param userId          owner the row belongs (or will belong) to.
     * @param id              client-generated primary key of the row being merged.
     * @param clientUpdatedAt device-clock instant of the edit being pushed; compared against the
     *                        stored row's own {@code clientUpdatedAt} to decide the winner.
     * @param clientDeletedAt non-null if the client deleted this row offline; applied verbatim to
     *                        the winning entity's {@code deletedAt} so the deletion can be
     *                        replayed to other devices.
     * @param finder          looks up the existing row for this id, scoped to {@code userId}.
     * @param factory         creates a blank entity instance when no existing row is found.
     * @param applyFields     copies the entity-specific fields (name/kind/icon for a category,
     *                        amount/currency/... for a transaction) from the pushed change onto
     *                        the winning entity.
     * @param saver           persists the winning entity.
     * @param <T>              the syncable entity type being merged ({@link Category} or {@link
     *                        MoneyTransaction}).
     */
    private <T extends SyncableEntity> void merge(Long userId,
                                                    UUID id,
                                                    Instant clientUpdatedAt,
                                                    Instant clientDeletedAt,
                                                    Supplier<Optional<T>> finder,
                                                    Supplier<T> factory,
                                                    Consumer<T> applyFields,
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
