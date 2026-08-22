package com.selfutil.travelmanager.trip.service;

import com.selfutil.travelmanager.trip.dto.response.SettlementResponse;
import com.selfutil.travelmanager.trip.dto.response.SettlementTransaction;
import com.selfutil.travelmanager.trip.entity.Expense;
import com.selfutil.travelmanager.trip.entity.ExpenseSplit;
import com.selfutil.travelmanager.trip.entity.Trip;
import com.selfutil.travelmanager.trip.entity.TripMember;
import com.selfutil.travelmanager.trip.repository.ExpenseRepository;
import com.selfutil.travelmanager.trip.repository.ExpenseSplitRepository;
import com.selfutil.travelmanager.trip.repository.TripMemberRepository;
import com.selfutil.travelmanager.trip.service.external.UserSummary;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.AbstractMap;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Computes each trip member's net balance (who's owed money vs. who owes) from every
 * expense + split, converts everything to the trip's default currency, then reduces
 * it to a minimal set of settling transactions via a greedy debt-simplification
 * ("netting") algorithm — trip-service/CLAUDE.md §5/§6.
 */
@Service
public class SettlementService {

    private final TripAccessGuard tripAccessGuard;
    private final TripMemberRepository tripMemberRepository;
    private final ExpenseRepository expenseRepository;
    private final ExpenseSplitRepository expenseSplitRepository;
    private final CurrencyExchangeService currencyExchangeService;
    private final UserServiceClient userServiceClient;

    public SettlementService(TripAccessGuard tripAccessGuard,
                              TripMemberRepository tripMemberRepository,
                              ExpenseRepository expenseRepository,
                              ExpenseSplitRepository expenseSplitRepository,
                              CurrencyExchangeService currencyExchangeService,
                              UserServiceClient userServiceClient) {
        this.tripAccessGuard = tripAccessGuard;
        this.tripMemberRepository = tripMemberRepository;
        this.expenseRepository = expenseRepository;
        this.expenseSplitRepository = expenseSplitRepository;
        this.currencyExchangeService = currencyExchangeService;
        this.userServiceClient = userServiceClient;
    }

    @Transactional(readOnly = true)
    public SettlementResponse settle(Long tripId, Long userId, String bearerToken) {
        Trip trip = tripAccessGuard.requireMembership(tripId, userId);
        Map<Long, BigDecimal> balances = computeBalances(trip);
        correctRoundingResidual(balances);

        List<NetTransfer> netTransfers = netBalances(balances);
        List<SettlementTransaction> transactions = netTransfers.stream()
                .map(t -> new SettlementTransaction(
                        t.fromUserId(), displayNameOf(bearerToken, t.fromUserId()),
                        t.toUserId(), displayNameOf(bearerToken, t.toUserId()),
                        t.amount()))
                .toList();

        return new SettlementResponse(trip.getDefaultCurrency(), transactions);
    }

    private Map<Long, BigDecimal> computeBalances(Trip trip) {
        Map<Long, BigDecimal> balances = new HashMap<>();
        for (TripMember member : tripMemberRepository.findByTripId(trip.getId())) {
            balances.put(member.getUserId(), BigDecimal.ZERO.setScale(2));
        }

        for (Expense expense : expenseRepository.findByTripId(trip.getId())) {
            BigDecimal convertedAmount = currencyExchangeService.convert(
                    expense.getAmount(), expense.getCurrency(), trip.getDefaultCurrency());
            balances.merge(expense.getPaidBy(), convertedAmount, BigDecimal::add);

            for (ExpenseSplit split : expenseSplitRepository.findByExpenseId(expense.getId())) {
                BigDecimal convertedSplit = currencyExchangeService.convert(
                        split.getAmount(), expense.getCurrency(), trip.getDefaultCurrency());
                balances.merge(split.getUserId(), convertedSplit.negate(), BigDecimal::add);
            }
        }
        return balances;
    }

    /**
     * Independent currency conversions can leave a few cents of residual (an expense's
     * total and the sum of its converted splits may round differently). Force the sum
     * of all balances back to exactly zero by absorbing the residual into whichever
     * balance has the largest magnitude, so netting always terminates cleanly.
     */
    static void correctRoundingResidual(Map<Long, BigDecimal> balances) {
        if (balances.isEmpty()) {
            return;
        }
        BigDecimal total = balances.values().stream().reduce(BigDecimal.ZERO, BigDecimal::add);
        if (total.compareTo(BigDecimal.ZERO) == 0) {
            return;
        }
        Long largest = balances.entrySet().stream()
                .max(Comparator.comparing(e -> e.getValue().abs()))
                .map(Map.Entry::getKey)
                .orElseThrow();
        balances.merge(largest, total.negate(), BigDecimal::add);
    }

    /** Pure greedy debt-simplification: repeatedly settle the largest creditor against the largest debtor. */
    static List<NetTransfer> netBalances(Map<Long, BigDecimal> balances) {
        Comparator<Map.Entry<Long, BigDecimal>> byAmountDescThenUserId =
                Comparator.<Map.Entry<Long, BigDecimal>, BigDecimal>comparing(Map.Entry::getValue).reversed()
                        .thenComparing(Map.Entry::getKey);

        List<Map.Entry<Long, BigDecimal>> creditors = new ArrayList<>();
        List<Map.Entry<Long, BigDecimal>> debtors = new ArrayList<>();
        for (Map.Entry<Long, BigDecimal> entry : balances.entrySet()) {
            int cmp = entry.getValue().compareTo(BigDecimal.ZERO);
            if (cmp > 0) {
                creditors.add(new AbstractMap.SimpleEntry<>(entry.getKey(), entry.getValue()));
            } else if (cmp < 0) {
                debtors.add(new AbstractMap.SimpleEntry<>(entry.getKey(), entry.getValue().negate()));
            }
        }
        creditors.sort(byAmountDescThenUserId);
        debtors.sort(byAmountDescThenUserId);

        List<NetTransfer> transfers = new ArrayList<>();
        int ci = 0;
        int di = 0;
        while (ci < creditors.size() && di < debtors.size()) {
            Map.Entry<Long, BigDecimal> creditor = creditors.get(ci);
            Map.Entry<Long, BigDecimal> debtor = debtors.get(di);
            BigDecimal settleAmount = creditor.getValue().min(debtor.getValue());

            transfers.add(new NetTransfer(debtor.getKey(), creditor.getKey(), settleAmount));

            BigDecimal remainingCredit = creditor.getValue().subtract(settleAmount);
            BigDecimal remainingDebt = debtor.getValue().subtract(settleAmount);
            creditors.set(ci, new AbstractMap.SimpleEntry<>(creditor.getKey(), remainingCredit));
            debtors.set(di, new AbstractMap.SimpleEntry<>(debtor.getKey(), remainingDebt));

            if (remainingCredit.compareTo(BigDecimal.ZERO) == 0) {
                ci++;
            }
            if (remainingDebt.compareTo(BigDecimal.ZERO) == 0) {
                di++;
            }
        }
        return transfers;
    }

    private String displayNameOf(String bearerToken, Long userId) {
        UserSummary summary = userServiceClient.getUser(bearerToken, userId);
        return summary != null ? summary.displayName() : null;
    }

    public record NetTransfer(Long fromUserId, Long toUserId, BigDecimal amount) {
    }
}
