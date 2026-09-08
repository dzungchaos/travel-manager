package com.selfutil.travelmanager.trip.service;

import com.selfutil.travelmanager.trip.dto.request.CreateExpenseRequest;
import com.selfutil.travelmanager.trip.dto.request.ExpenseSplitRequest;
import com.selfutil.travelmanager.trip.dto.response.ExpenseResponse;
import com.selfutil.travelmanager.trip.dto.response.ExpenseSplitResponse;
import com.selfutil.travelmanager.trip.entity.Expense;
import com.selfutil.travelmanager.trip.entity.ExpenseSplit;
import com.selfutil.travelmanager.trip.entity.Place;
import com.selfutil.travelmanager.trip.entity.TripMember;
import com.selfutil.travelmanager.trip.entity.enums.ExpenseCategory;
import com.selfutil.travelmanager.trip.exception.InvalidExpenseSplitException;
import com.selfutil.travelmanager.trip.repository.ExpenseRepository;
import com.selfutil.travelmanager.trip.repository.ExpenseSpecifications;
import com.selfutil.travelmanager.trip.repository.ExpenseSplitRepository;
import com.selfutil.travelmanager.trip.repository.TripMemberRepository;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

/**
 * Layer: service. Expense creation (with category auto-suggestion, custom or equal
 * splitting, and optional place linking) and filtered listing. This is the sole writer of
 * {@link Expense}/{@link ExpenseSplit} rows, which {@code SettlementService} later reads to
 * compute balances.
 */
@Service
public class ExpenseService {

    private final TripAccessGuard tripAccessGuard;
    private final TripMemberRepository tripMemberRepository;
    private final ExpenseRepository expenseRepository;
    private final ExpenseSplitRepository expenseSplitRepository;
    private final ExpenseCategorySuggestionService categorySuggestionService;
    private final PlaceService placeService;

    public ExpenseService(TripAccessGuard tripAccessGuard,
                           TripMemberRepository tripMemberRepository,
                           ExpenseRepository expenseRepository,
                           ExpenseSplitRepository expenseSplitRepository,
                           ExpenseCategorySuggestionService categorySuggestionService,
                           PlaceService placeService) {
        this.tripAccessGuard = tripAccessGuard;
        this.tripMemberRepository = tripMemberRepository;
        this.expenseRepository = expenseRepository;
        this.expenseSplitRepository = expenseSplitRepository;
        this.categorySuggestionService = categorySuggestionService;
        this.placeService = placeService;
    }

    /**
     * Called by {@code POST /api/v1/trips/{tripId}/expenses} (ExpenseForm in web-app's
     * TripDetailPage "Chi tiêu" tab / ExpenseFormScreen in mobile-app). Applies every
     * fallback rule documented in trip-service/CLAUDE.md §5:
     * <ul>
     *   <li>{@code category} omitted → delegates to {@link ExpenseCategorySuggestionService}
     *       (keyword match on {@code title}, defaulting to {@code KHAC})</li>
     *   <li>{@code spentAt} omitted → defaults to {@link Instant#now()}</li>
     *   <li>{@code splits} non-empty → custom split, validated to sum exactly to {@code amount}
     *       (see {@link #resolveCustomSplits}); otherwise an equal split is computed across
     *       {@code participantUserIds} or every trip member (see {@link #resolveEqualSplits})</li>
     *   <li>{@code placeId} or {@code newPlace} → links an existing place or creates+links a
     *       new one via {@link PlaceService} (see {@link #resolvePlaceId})</li>
     * </ul>
     *
     * @param tripId  the trip to log the expense against
     * @param userId  the caller's user id, from their JWT — must be a trip member (does not
     *                need to be the payer; anyone in the trip can log an expense on
     *                someone else's behalf)
     * @param request expense details — see {@link CreateExpenseRequest}
     * @return the created expense with its resolved category, splits, and place
     * @throws com.selfutil.travelmanager.trip.exception.TripNotFoundException if the trip
     *         doesn't exist or the caller isn't a member
     * @throws InvalidExpenseSplitException if {@code paidBy}/a split's {@code userId} isn't a
     *         trip member, if custom splits don't sum to {@code amount}, or if there are no
     *         participants to split an equal split among
     * @throws com.selfutil.travelmanager.trip.exception.PlaceNotFoundException if {@code placeId}
     *         doesn't reference an existing place in this trip
     */
    @Transactional
    public ExpenseResponse createExpense(Long tripId, Long userId, CreateExpenseRequest request) {
        tripAccessGuard.requireMembership(tripId, userId);

        List<Long> memberIds = tripMemberRepository.findByTripId(tripId).stream()
                .map(TripMember::getUserId)
                .toList();
        requireTripMember(memberIds, request.paidBy(), "Người trả tiền không phải thành viên chuyến đi");

        BigDecimal amount = request.amount().setScale(2, RoundingMode.HALF_UP);
        Long placeId = resolvePlaceId(tripId, request);

        Expense expense = Expense.builder()
                .tripId(tripId)
                .title(request.title())
                .amount(amount)
                .currency(request.currency().toUpperCase(Locale.ROOT))
                .category(request.category() != null ? request.category() : categorySuggestionService.suggest(request.title()))
                .paidBy(request.paidBy())
                .spentAt(request.spentAt() != null ? request.spentAt() : Instant.now())
                .placeId(placeId)
                .build();
        expense = expenseRepository.save(expense);
        Long expenseId = expense.getId();

        List<ExpenseSplit> splits = resolveSplits(memberIds, amount, request);
        splits.forEach(s -> s.setExpenseId(expenseId));
        splits = expenseSplitRepository.saveAll(splits);

        return toResponse(expense, splits);
    }

    /**
     * Called by {@code GET /api/v1/trips/{tripId}/expenses?category=&fromDate=&toDate=}
     * (ExpenseList + ExpenseFilterBar in web-app's "Chi tiêu" tab / ExpenseListScreen in
     * mobile-app). Filters are built via {@link ExpenseSpecifications} — see that class's
     * Javadoc for why Criteria API is used instead of a JPQL "IS NULL" query.
     *
     * @param tripId   the trip whose expenses to list
     * @param userId   the caller's user id, from their JWT — must be a trip member
     * @param category filter to this category only, or {@code null} for every category
     * @param fromDate inclusive lower bound on {@code spentAt}, or {@code null} for no lower bound
     * @param toDate   inclusive upper bound on {@code spentAt}, or {@code null} for no upper bound
     * @return matching expenses, newest ({@code spentAt}) first
     * @throws com.selfutil.travelmanager.trip.exception.TripNotFoundException if the trip
     *         doesn't exist or the caller isn't a member
     */
    @Transactional(readOnly = true)
    public List<ExpenseResponse> filter(Long tripId, Long userId, ExpenseCategory category,
                                         Instant fromDate, Instant toDate) {
        tripAccessGuard.requireMembership(tripId, userId);

        Specification<Expense> spec = Specification.allOf(ExpenseSpecifications.tripIs(tripId))
                .and(ExpenseSpecifications.categoryIs(category))
                .and(ExpenseSpecifications.spentBetween(fromDate, toDate));

        return expenseRepository.findAll(spec, Sort.by(Sort.Direction.DESC, "spentAt")).stream()
                .map(expense -> toResponse(expense, expenseSplitRepository.findByExpenseId(expense.getId())))
                .toList();
    }

    /** Resolves {@code request.placeId()}/{@code request.newPlace()} to a place id to store on the expense, or {@code null} if neither was supplied. At most one is expected to be set. */
    private Long resolvePlaceId(Long tripId, CreateExpenseRequest request) {
        if (request.placeId() != null) {
            Place place = placeService.requirePlace(tripId, request.placeId());
            return place.getId();
        }
        if (request.newPlace() != null) {
            return placeService.createFromExpense(tripId, request.newPlace()).getId();
        }
        return null;
    }

    /** Dispatches to custom-split or equal-split resolution depending on whether {@code request.splits()} was supplied. */
    private List<ExpenseSplit> resolveSplits(List<Long> memberIds, BigDecimal amount, CreateExpenseRequest request) {
        if (request.splits() != null && !request.splits().isEmpty()) {
            return resolveCustomSplits(memberIds, amount, request.splits());
        }
        return resolveEqualSplits(memberIds, amount, request.participantUserIds());
    }

    /**
     * Builds split rows directly from the client-supplied per-member amounts, after
     * validating every referenced user is a trip member and that the amounts sum exactly to
     * the expense total.
     *
     * @throws InvalidExpenseSplitException if any split's {@code userId} isn't a trip member,
     *         or if the split amounts don't sum exactly to {@code amount}
     */
    private List<ExpenseSplit> resolveCustomSplits(List<Long> memberIds, BigDecimal amount,
                                                     List<ExpenseSplitRequest> requestedSplits) {
        BigDecimal sum = BigDecimal.ZERO;
        List<ExpenseSplit> splits = new ArrayList<>();
        for (ExpenseSplitRequest split : requestedSplits) {
            requireTripMember(memberIds, split.userId(), "Người chia tiền không phải thành viên chuyến đi");
            BigDecimal splitAmount = split.amount().setScale(2, RoundingMode.HALF_UP);
            sum = sum.add(splitAmount);
            splits.add(ExpenseSplit.builder().userId(split.userId()).amount(splitAmount).build());
        }
        if (sum.compareTo(amount) != 0) {
            throw new InvalidExpenseSplitException(
                    "Tổng tiền chia (%s) không khớp số tiền khoản chi (%s)".formatted(sum, amount));
        }
        return splits;
    }

    /**
     * Divides {@code amount} evenly among {@code participantUserIds} (or every current trip
     * member, if that list is empty/omitted).
     *
     * <p><b>Rounding algorithm:</b> integer-divides {@code amount} by the participant count
     * using {@link RoundingMode#DOWN} to get a base share (e.g. 100.00 / 3 = 33.33, with
     * 0.01 left over), then computes the leftover cents as
     * {@code amount - baseShare * count}. Those leftover cents are distributed one cent at a
     * time to participants sorted by ascending user id — so the first {@code remainderCents}
     * participants (by id) get {@code baseShare + 0.01} and the rest get exactly
     * {@code baseShare}. Sorting by user id (rather than, say, split order) makes the result
     * deterministic and reproducible for the same input, and guarantees the split amounts
     * always sum back to exactly {@code amount} — no participant is ever silently short a
     * cent due to rounding, which would otherwise make {@code SettlementService}'s balances
     * fail to net to zero.
     *
     * @throws InvalidExpenseSplitException if any explicit {@code participantUserIds} entry
     *         isn't a trip member, or if there are no participants to split among (e.g. the
     *         trip currently has zero members, which shouldn't normally happen since the
     *         creator is always added as the first member)
     */
    private List<ExpenseSplit> resolveEqualSplits(List<Long> memberIds, BigDecimal amount, List<Long> participantUserIds) {
        List<Long> participants = participantUserIds != null && !participantUserIds.isEmpty()
                ? participantUserIds : memberIds;
        participants.forEach(userId -> requireTripMember(memberIds, userId, "Người tham gia chia tiền không phải thành viên chuyến đi"));
        if (participants.isEmpty()) {
            throw new InvalidExpenseSplitException("Chuyến đi chưa có thành viên nào để chia tiền");
        }

        int count = participants.size();
        BigDecimal baseShare = amount.divide(BigDecimal.valueOf(count), 2, RoundingMode.DOWN);
        BigDecimal remainder = amount.subtract(baseShare.multiply(BigDecimal.valueOf(count)));
        int remainderCents = remainder.movePointRight(2).intValueExact();

        // Distribute the leftover cents (from rounding down) one-by-one, in a stable order,
        // so the split total always sums exactly back to `amount`.
        List<Long> ordered = participants.stream().sorted(Comparator.naturalOrder()).toList();
        List<ExpenseSplit> splits = new ArrayList<>();
        for (int i = 0; i < ordered.size(); i++) {
            BigDecimal share = i < remainderCents ? baseShare.add(new BigDecimal("0.01")) : baseShare;
            splits.add(ExpenseSplit.builder().userId(ordered.get(i)).amount(share).build());
        }
        return splits;
    }

    /** Throws {@link InvalidExpenseSplitException} with {@code message} unless {@code userId} is in {@code memberIds}. */
    private void requireTripMember(List<Long> memberIds, Long userId, String message) {
        if (!memberIds.contains(userId)) {
            throw new InvalidExpenseSplitException(message);
        }
    }

    /** Maps an {@link Expense} entity plus its {@link ExpenseSplit} rows to the API's {@link ExpenseResponse}. */
    private ExpenseResponse toResponse(Expense expense, List<ExpenseSplit> splits) {
        List<ExpenseSplitResponse> splitResponses = splits.stream()
                .map(s -> new ExpenseSplitResponse(s.getUserId(), s.getAmount()))
                .toList();
        return new ExpenseResponse(
                expense.getId(), expense.getTripId(), expense.getTitle(), expense.getAmount(),
                expense.getCurrency(), expense.getCategory(), expense.getPaidBy(), expense.getSpentAt(),
                expense.getPlaceId(), splitResponses, expense.getCreatedAt());
    }
}
