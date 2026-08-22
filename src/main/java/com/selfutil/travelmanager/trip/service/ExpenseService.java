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

    private List<ExpenseSplit> resolveSplits(List<Long> memberIds, BigDecimal amount, CreateExpenseRequest request) {
        if (request.splits() != null && !request.splits().isEmpty()) {
            return resolveCustomSplits(memberIds, amount, request.splits());
        }
        return resolveEqualSplits(memberIds, amount, request.participantUserIds());
    }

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

    private void requireTripMember(List<Long> memberIds, Long userId, String message) {
        if (!memberIds.contains(userId)) {
            throw new InvalidExpenseSplitException(message);
        }
    }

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
