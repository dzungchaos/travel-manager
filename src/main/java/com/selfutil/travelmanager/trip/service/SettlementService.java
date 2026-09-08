package com.selfutil.travelmanager.trip.service;

import com.selfutil.travelmanager.trip.dto.response.SettlementResponse;
import com.selfutil.travelmanager.trip.dto.response.SettlementTransaction;
import com.selfutil.travelmanager.trip.entity.Expense;
import com.selfutil.travelmanager.trip.entity.ExpenseSplit;
import com.selfutil.travelmanager.trip.entity.SettlementPayment;
import com.selfutil.travelmanager.trip.entity.Trip;
import com.selfutil.travelmanager.trip.entity.TripMember;
import com.selfutil.travelmanager.trip.repository.ExpenseRepository;
import com.selfutil.travelmanager.trip.repository.ExpenseSplitRepository;
import com.selfutil.travelmanager.trip.repository.SettlementPaymentRepository;
import com.selfutil.travelmanager.trip.repository.TripMemberRepository;
import com.selfutil.travelmanager.trip.service.external.UserSummary;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.AbstractMap;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Layer: service. Computes who owes whom in a trip and lets the creditor confirm a debt
 * as paid.
 *
 * <p><b>Settlement algorithm (called by {@link #settle}, and internally by
 * {@link #confirmPayment} and by {@code ExpenseExportService} for the "Công nợ" sheet):</b>
 * <ol>
 *   <li><b>Compute raw balances</b> ({@link #computeBalances}) — for every expense in the
 *       trip, the payer's balance increases by the (currency-converted) expense amount and
 *       each split participant's balance decreases by their (currency-converted) share.
 *       After processing every expense, a member's balance is positive if they are owed
 *       money overall, negative if they owe money overall, both already expressed in the
 *       trip's {@code defaultCurrency}.</li>
 *   <li><b>Net in confirmed payments</b> ({@link #applyConfirmedPayments}) — every
 *       {@link SettlementPayment} recorded via {@link #confirmPayment} is folded into the
 *       same balance map (payer's balance goes up, recipient's goes down by the paid
 *       amount) <em>before</em> the minimization step below. See that method's Javadoc for
 *       why this is done at the balance level rather than against a specific transaction.</li>
 *   <li><b>Correct rounding residual</b> ({@link #correctRoundingResidual}) — currency
 *       conversion on the expense total and on each split independently can leave the
 *       balances not summing to exactly zero by a cent or two; force it back to zero so
 *       the minimization step always terminates cleanly.</li>
 *   <li><b>Minimize to a transaction list</b> ({@link #netBalances}) — a greedy
 *       debt-simplification pass: sort everyone with a positive balance ("creditors") and
 *       everyone with a negative balance ("debtors") descending by amount, then repeatedly
 *       take the largest creditor and the largest debtor and settle
 *       {@code min(creditorAmount, debtorAmount)} between them, recording one
 *       {@link NetTransfer}. Whichever side hits zero first advances to the next person;
 *       the other keeps its remainder and is matched again on the next iteration. This
 *       produces at most {@code N-1} transactions for {@code N} people with a nonzero
 *       balance (proven by the fact that each iteration fully zeroes out at least one
 *       person), which is the point of "netting": instead of everyone settling every pair
 *       they transacted with, only a minimal set of payments is needed to zero every
 *       balance out.</li>
 * </ol>
 *
 * <p>This greedy pairing is <b>not stable</b> across recomputations — if expenses change
 * between two calls to {@link #settle}, the algorithm can pair completely different people
 * together even if nobody's total balance changed, because it only depends on the sorted
 * order of balances, not on transaction history. This is the reason
 * {@link #confirmPayment} nets against a person's overall balance rather than against a
 * specific {@code (from, to)} pair — see trip-service/CLAUDE.md §7.3 for the full design
 * rationale.
 */
@Service
public class SettlementService {

    private final TripAccessGuard tripAccessGuard;
    private final TripMemberRepository tripMemberRepository;
    private final ExpenseRepository expenseRepository;
    private final ExpenseSplitRepository expenseSplitRepository;
    private final SettlementPaymentRepository settlementPaymentRepository;
    private final CurrencyExchangeService currencyExchangeService;
    private final UserServiceClient userServiceClient;

    public SettlementService(TripAccessGuard tripAccessGuard,
                              TripMemberRepository tripMemberRepository,
                              ExpenseRepository expenseRepository,
                              ExpenseSplitRepository expenseSplitRepository,
                              SettlementPaymentRepository settlementPaymentRepository,
                              CurrencyExchangeService currencyExchangeService,
                              UserServiceClient userServiceClient) {
        this.tripAccessGuard = tripAccessGuard;
        this.tripMemberRepository = tripMemberRepository;
        this.expenseRepository = expenseRepository;
        this.expenseSplitRepository = expenseSplitRepository;
        this.settlementPaymentRepository = settlementPaymentRepository;
        this.currencyExchangeService = currencyExchangeService;
        this.userServiceClient = userServiceClient;
    }

    /**
     * Called by {@code GET /api/v1/trips/{tripId}/settlement} (SettlementScreen /
     * SettlementSummary — see README "Xem công nợ"), and internally by
     * {@code ExpenseExportService} to build the "Công nợ" sheet of the Excel export.
     * Recomputes the full settlement from scratch every call (no cached result) —
     * see the class Javadoc for the algorithm.
     *
     * @param tripId      the trip to settle
     * @param userId      the caller's id, from their JWT — must be a member of the trip
     * @param bearerToken the caller's raw {@code Authorization} header value, forwarded to
     *                    user-service to resolve each transaction party's display name
     * @return the minimized list of settling transactions, in the trip's default currency
     * @throws com.selfutil.travelmanager.trip.exception.TripNotFoundException if the trip
     *         doesn't exist or the caller isn't a member (404 either way — see that exception's Javadoc)
     */
    @Transactional(readOnly = true)
    public SettlementResponse settle(Long tripId, Long userId, String bearerToken) {
        Trip trip = tripAccessGuard.requireMembership(tripId, userId);
        return toResponse(trip, netTransfersOf(trip), bearerToken);
    }

    /**
     * Called by {@code POST /api/v1/trips/{tripId}/settlement/payments} (the "Đã nhận" /
     * "Xác nhận đã nhận tất cả" buttons on SettlementSummary in web-app and SettlementScreen
     * in mobile-app — see README "Xác nhận đã trả nợ"). Records that {@code fromUserId} has
     * paid the caller ({@code callerId}) in full for their currently outstanding debt.
     * {@code toUserId} is always the caller — enforced by the controller always passing
     * {@code currentUserId(authentication)} here, never a value from the request body — which
     * is what guarantees only the actual creditor can confirm a payment to themselves; no
     * separate authorization check is needed.
     *
     * <p><b>Algorithm:</b> recompute the current netted transactions (same as {@link #settle}),
     * filter to those owed to {@code callerId} (and, if {@code fromUserId} is given, further
     * filtered to that specific debtor), then persist one {@link SettlementPayment} per
     * matching transaction with today's confirmed amount. Because {@link #applyConfirmedPayments}
     * folds these into the balance computation on every future call, the debt reappears only
     * to the extent new expenses create new debt after this confirmation — never as a
     * duplicate of what was just paid.
     *
     * @param tripId      the trip whose debt is being confirmed paid
     * @param callerId    the confirming user's id, from their JWT — always the payment recipient
     * @param fromUserId  the specific debtor to confirm, or {@code null} to confirm every debt
     *                    currently owed to {@code callerId} in this trip (the "confirm all" bulk action)
     * @param bearerToken the caller's raw {@code Authorization} header value, forwarded to
     *                    user-service for the recomputed response's display names
     * @return the settlement recomputed with the new payment(s) applied, so the client can
     *         update its UI immediately without a follow-up {@code GET}
     * @throws com.selfutil.travelmanager.trip.exception.TripNotFoundException if the trip
     *         doesn't exist or the caller isn't a member
     * @throws IllegalArgumentException if there is no matching outstanding debt to confirm
     *         (mapped to {@code 400} by {@code GlobalExceptionHandler})
     */
    @Transactional
    public SettlementResponse confirmPayment(Long tripId, Long callerId, Long fromUserId, String bearerToken) {
        Trip trip = tripAccessGuard.requireMembership(tripId, callerId);
        List<NetTransfer> owedToCaller = netTransfersOf(trip).stream()
                .filter(t -> t.toUserId().equals(callerId))
                .filter(t -> fromUserId == null || t.fromUserId().equals(fromUserId))
                .toList();

        if (owedToCaller.isEmpty()) {
            throw new IllegalArgumentException("Không có khoản nợ nào cần xác nhận");
        }

        Instant now = Instant.now();
        for (NetTransfer transfer : owedToCaller) {
            settlementPaymentRepository.save(SettlementPayment.builder()
                    .tripId(tripId)
                    .fromUserId(transfer.fromUserId())
                    .toUserId(callerId)
                    .amount(transfer.amount())
                    .confirmedAt(now)
                    .build());
        }

        return toResponse(trip, netTransfersOf(trip), bearerToken);
    }

    /** Maps the internal {@link NetTransfer} list to the API's {@link SettlementResponse}, resolving each party's display name. */
    private SettlementResponse toResponse(Trip trip, List<NetTransfer> netTransfers, String bearerToken) {
        Map<Long, String> displayNames = resolveDisplayNames(bearerToken, netTransfers);
        List<SettlementTransaction> transactions = netTransfers.stream()
                .map(t -> new SettlementTransaction(
                        t.fromUserId(), displayNames.get(t.fromUserId()),
                        t.toUserId(), displayNames.get(t.toUserId()),
                        t.amount()))
                .toList();
        return new SettlementResponse(trip.getDefaultCurrency(), transactions);
    }

    /**
     * Resolves every distinct user referenced across {@code netTransfers} (as either payer
     * or payee) to a display name in one pass, instead of calling user-service once per
     * transaction leg — the same person routinely appears in several transactions (e.g. the
     * single biggest creditor is the "to" side of every transfer), so this avoids redundant
     * lookups (each still cheap thanks to {@link UserServiceClient}'s Redis cache, but
     * redundant round-trips regardless). Mirrors the same dedup-then-resolve approach used
     * in {@code ExpenseExportService.resolveDisplayNames}.
     */
    private Map<Long, String> resolveDisplayNames(String bearerToken, List<NetTransfer> netTransfers) {
        Set<Long> userIds = new LinkedHashSet<>();
        for (NetTransfer transfer : netTransfers) {
            userIds.add(transfer.fromUserId());
            userIds.add(transfer.toUserId());
        }
        Map<Long, String> displayNames = new HashMap<>();
        for (Long userId : userIds) {
            UserSummary summary = userServiceClient.getUser(bearerToken, userId);
            displayNames.put(userId, summary != null ? summary.displayName() : null);
        }
        return displayNames;
    }

    /** Raw expense-derived balances, netted against confirmed {@link SettlementPayment}s, then minimized. Shared by {@link #settle} and {@link #confirmPayment}. */
    private List<NetTransfer> netTransfersOf(Trip trip) {
        Map<Long, BigDecimal> balances = computeBalances(trip);
        applyConfirmedPayments(trip.getId(), balances);
        correctRoundingResidual(balances);
        return netBalances(balances);
    }

    /**
     * Step 1 of the algorithm (see class Javadoc): derives each member's net balance purely
     * from expenses and splits, with every amount converted to the trip's default currency.
     * Every current trip member starts at {@code 0.00} (so someone who never paid or owed
     * anything still appears with a zero balance rather than being absent from the map),
     * then for each expense the payer's balance is credited the full converted amount and
     * every split's owner is debited their converted share.
     */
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
     * Step 2 of the algorithm (see class Javadoc): a confirmed payment from X to Y is netted
     * against each person's <em>overall</em> balance (X's debt shrinks, Y's credit shrinks by
     * the same amount) rather than against a specific from/to pair in the netted transaction
     * list — that pairing is an artifact of the greedy algorithm in {@link #netBalances} and
     * is not guaranteed to reproduce the same pairs across recomputations as expenses change,
     * so a payment tied to a stale pair could silently stop applying. Netting at the balance
     * level is stable regardless of how the algorithm happens to pair people up on any given
     * call — see trip-service/CLAUDE.md §7.3.
     */
    private void applyConfirmedPayments(Long tripId, Map<Long, BigDecimal> balances) {
        for (SettlementPayment payment : settlementPaymentRepository.findByTripId(tripId)) {
            balances.merge(payment.getFromUserId(), payment.getAmount(), BigDecimal::add);
            balances.merge(payment.getToUserId(), payment.getAmount().negate(), BigDecimal::add);
        }
    }

    /**
     * Step 3 of the algorithm (see class Javadoc): independent currency conversions can leave
     * a few cents of residual (an expense's total and the sum of its converted splits may
     * round differently). Force the sum of all balances back to exactly zero by absorbing the
     * residual into whichever balance has the largest magnitude, so netting always terminates
     * cleanly (the greedy loop in {@link #netBalances} relies on total credits equaling total
     * debits).
     *
     * @param balances user id → net balance in the trip's default currency, mutated in place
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

    /**
     * Step 4 of the algorithm (see class Javadoc): pure greedy debt-simplification —
     * repeatedly settles the largest remaining creditor against the largest remaining
     * debtor, advancing past whichever side is fully settled first, until either list is
     * exhausted. Ties in amount are broken by ascending user id for deterministic output
     * (stable test expectations; no business meaning to the tie-break itself).
     *
     * <p>Package-private (not {@code private}) and static so
     * {@code SettlementServiceTest} can exercise the pure algorithm directly with
     * hand-built balance maps, without needing a full mocked {@link SettlementService}
     * instance for every scenario (2-person, N-person, zero-balance, rounding-residual —
     * see trip-service/CLAUDE.md §6).
     *
     * @param balances user id → net balance (positive = owed money, negative = owes money,
     *                 zero = ignored); must already sum to exactly zero (see {@link #correctRoundingResidual})
     * @return the minimal list of transfers that zeroes out every balance — at most
     *         {@code N-1} entries for {@code N} people with a nonzero balance
     */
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

    /**
     * One minimized settling transaction produced by {@link #netBalances}: {@code fromUserId}
     * owes {@code toUserId} exactly {@code amount} (in the trip's default currency) to zero
     * out both their balances relative to each other after netting.
     *
     * @param fromUserId the debtor
     * @param toUserId   the creditor
     * @param amount     always positive; the amount {@code fromUserId} must pay {@code toUserId}
     */
    public record NetTransfer(Long fromUserId, Long toUserId, BigDecimal amount) {
    }
}
