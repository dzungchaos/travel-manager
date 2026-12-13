package com.selfutil.travelmanager.trip.service;

import com.selfutil.travelmanager.trip.config.CurrencyExchangeProperties;
import com.selfutil.travelmanager.trip.dto.response.SettlementResponse;
import com.selfutil.travelmanager.trip.entity.Expense;
import com.selfutil.travelmanager.trip.entity.ExpenseSplit;
import com.selfutil.travelmanager.trip.entity.SettlementPayment;
import com.selfutil.travelmanager.trip.entity.Trip;
import com.selfutil.travelmanager.trip.entity.TripMember;
import com.selfutil.travelmanager.trip.repository.ExpenseRepository;
import com.selfutil.travelmanager.trip.repository.ExpenseSplitRepository;
import com.selfutil.travelmanager.trip.repository.SettlementPaymentRepository;
import com.selfutil.travelmanager.trip.repository.TripMemberRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class SettlementServiceTest {

    @Test
    void twoUsers_simpleDebt_producesOneTransaction() {
        Map<Long, BigDecimal> balances = balances(
                1L, "-100.00",
                2L, "100.00");

        List<SettlementService.NetTransfer> transfers = SettlementService.netBalances(balances);

        assertThat(transfers).containsExactly(new SettlementService.NetTransfer(1L, 2L, new BigDecimal("100.00")));
    }

    @Test
    void manyUsers_oneCreditorTwoDebtors_settlesAgainstTheSingleCreditor() {
        // A paid 300 for a trip of 3 split equally 100 each -> A:+200, B:-100, C:-100
        Map<Long, BigDecimal> balances = balances(
                1L, "200.00",
                2L, "-100.00",
                3L, "-100.00");

        List<SettlementService.NetTransfer> transfers = SettlementService.netBalances(balances);

        assertThat(transfers).containsExactlyInAnyOrder(
                new SettlementService.NetTransfer(2L, 1L, new BigDecimal("100.00")),
                new SettlementService.NetTransfer(3L, 1L, new BigDecimal("100.00")));
    }

    @Test
    void zeroBalances_producesNoTransactions() {
        Map<Long, BigDecimal> balances = balances(
                1L, "0.00",
                2L, "0.00",
                3L, "0.00");

        assertThat(SettlementService.netBalances(balances)).isEmpty();
    }

    @Test
    void manyUsers_mixedCreditorsAndDebtors_isMinimalAndBalances() {
        // A:+150, B:+50, C:-120, D:-80  (sums to 0)
        Map<Long, BigDecimal> balances = balances(
                1L, "150.00",
                2L, "50.00",
                3L, "-120.00",
                4L, "-80.00");

        List<SettlementService.NetTransfer> transfers = SettlementService.netBalances(balances);

        // netting N participants needs at most N-1 transactions
        assertThat(transfers.size()).isLessThanOrEqualTo(3);

        // every debtor pays exactly what they owed, every creditor receives exactly what they're owed
        Map<Long, BigDecimal> paid = new HashMap<>();
        Map<Long, BigDecimal> received = new HashMap<>();
        for (SettlementService.NetTransfer t : transfers) {
            paid.merge(t.fromUserId(), t.amount(), BigDecimal::add);
            received.merge(t.toUserId(), t.amount(), BigDecimal::add);
        }
        assertThat(paid.get(3L)).isEqualByComparingTo("120.00");
        assertThat(paid.get(4L)).isEqualByComparingTo("80.00");
        assertThat(received.get(1L)).isEqualByComparingTo("150.00");
        assertThat(received.get(2L)).isEqualByComparingTo("50.00");
    }

    @Test
    void correctRoundingResidual_leftoverCent_isAbsorbedByLargestBalance() {
        // Independent currency conversions left 0.01 of residual instead of summing to zero.
        Map<Long, BigDecimal> balances = balances(
                1L, "100.01",
                2L, "-50.00",
                3L, "-50.00");

        SettlementService.correctRoundingResidual(balances);

        BigDecimal total = balances.values().stream().reduce(BigDecimal.ZERO, BigDecimal::add);
        assertThat(total).isEqualByComparingTo(BigDecimal.ZERO);
        // absorbed into user 1 (largest magnitude balance)
        assertThat(balances.get(1L)).isEqualByComparingTo("100.00");

        // netting still terminates cleanly afterwards
        List<SettlementService.NetTransfer> transfers = SettlementService.netBalances(balances);
        BigDecimal totalTransferred = transfers.stream().map(SettlementService.NetTransfer::amount)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        assertThat(totalTransferred).isEqualByComparingTo("100.00");
    }

    @Test
    void correctRoundingResidual_alreadyBalanced_isNoOp() {
        Map<Long, BigDecimal> balances = balances(1L, "50.00", 2L, "-50.00");

        SettlementService.correctRoundingResidual(balances);

        assertThat(balances.get(1L)).isEqualByComparingTo("50.00");
        assertThat(balances.get(2L)).isEqualByComparingTo("-50.00");
    }

    @Test
    void correctRoundingResidual_emptyMap_doesNotThrow() {
        SettlementService.correctRoundingResidual(new HashMap<>());
    }

    private static Map<Long, BigDecimal> balances(Object... pairs) {
        Map<Long, BigDecimal> balances = new HashMap<>();
        for (int i = 0; i < pairs.length; i += 2) {
            balances.put((Long) pairs[i], new BigDecimal((String) pairs[i + 1]));
        }
        return balances;
    }

    /**
     * user2 owes user1 100.00 (user1 paid a 200.00 expense, split 100/100), via a full
     * {@link SettlementService} instance with mocked repositories — covers
     * {@code confirmPayment}, which the pure {@code netBalances} tests above don't reach.
     */
    @org.junit.jupiter.api.Nested
    class ConfirmPaymentTest {

        private static final Long TRIP_ID = 1L;
        private static final Long DEBTOR_ID = 2L;
        private static final Long CREDITOR_ID = 1L;

        @Mock
        private TripAccessGuard tripAccessGuard;
        @Mock
        private TripMemberRepository tripMemberRepository;
        @Mock
        private ExpenseRepository expenseRepository;
        @Mock
        private ExpenseSplitRepository expenseSplitRepository;
        @Mock
        private SettlementPaymentRepository settlementPaymentRepository;
        @Mock
        private CurrencyExchangeService currencyExchangeService;
        @Mock
        private UserServiceClient userServiceClient;

        private final List<SettlementPayment> savedPayments = new ArrayList<>();
        private SettlementService settlementService;

        @BeforeEach
        void setUp() {
            settlementService = new SettlementService(tripAccessGuard, tripMemberRepository, expenseRepository,
                    expenseSplitRepository, settlementPaymentRepository, currencyExchangeService, userServiceClient);

            Trip trip = Trip.builder().id(TRIP_ID).defaultCurrency("VND").build();
            lenient().when(tripAccessGuard.requireMembership(TRIP_ID, CREDITOR_ID)).thenReturn(trip);
            lenient().when(tripAccessGuard.requireMembership(TRIP_ID, DEBTOR_ID)).thenReturn(trip);
            lenient().when(tripMemberRepository.findByTripId(TRIP_ID)).thenReturn(List.of(
                    TripMember.builder().tripId(TRIP_ID).userId(CREDITOR_ID).build(),
                    TripMember.builder().tripId(TRIP_ID).userId(DEBTOR_ID).build()));

            Expense expense = Expense.builder().id(10L).tripId(TRIP_ID)
                    .amount(new BigDecimal("200.00")).currency("VND").paidBy(CREDITOR_ID).build();
            lenient().when(expenseRepository.findByTripId(TRIP_ID)).thenReturn(List.of(expense));
            lenient().when(expenseSplitRepository.findByExpenseId(10L)).thenReturn(List.of(
                    ExpenseSplit.builder().expenseId(10L).userId(CREDITOR_ID).amount(new BigDecimal("100.00")).build(),
                    ExpenseSplit.builder().expenseId(10L).userId(DEBTOR_ID).amount(new BigDecimal("100.00")).build()));
            lenient().when(currencyExchangeService.convert(any(), any(), any())).thenAnswer(inv -> inv.getArgument(0));

            lenient().when(settlementPaymentRepository.findByTripId(TRIP_ID))
                    .thenAnswer(inv -> new ArrayList<>(savedPayments));
            lenient().when(settlementPaymentRepository.save(any())).thenAnswer(inv -> {
                SettlementPayment payment = inv.getArgument(0);
                savedPayments.add(payment);
                return payment;
            });
        }

        @Test
        void beforeConfirmation_settlementShowsTheDebt() {
            SettlementResponse response = settlementService.settle(TRIP_ID, CREDITOR_ID, "Bearer token");

            assertThat(response.transactions()).hasSize(1);
            assertThat(response.transactions().get(0).fromUserId()).isEqualTo(DEBTOR_ID);
            assertThat(response.transactions().get(0).toUserId()).isEqualTo(CREDITOR_ID);
            assertThat(response.transactions().get(0).amount()).isEqualByComparingTo("100.00");
        }

        @Test
        void confirmPayment_bySpecificDebtor_clearsTheDebt() {
            SettlementResponse response =
                    settlementService.confirmPayment(TRIP_ID, CREDITOR_ID, DEBTOR_ID, "Bearer token");

            assertThat(response.transactions()).isEmpty();
        }

        @Test
        void confirmPayment_withNullFromUserId_clearsEveryDebtOwedToCaller() {
            SettlementResponse response = settlementService.confirmPayment(TRIP_ID, CREDITOR_ID, null, "Bearer token");

            assertThat(response.transactions()).isEmpty();
        }

        @Test
        void confirmPayment_debtorCannotConfirmTheirOwnPayment_becauseNothingIsOwedToThem() {
            assertThatThrownBy(() -> settlementService.confirmPayment(TRIP_ID, DEBTOR_ID, CREDITOR_ID, "Bearer token"))
                    .isInstanceOf(IllegalArgumentException.class);
        }

        @Test
        void confirmPayment_whenNothingOwed_throws() {
            settlementService.confirmPayment(TRIP_ID, CREDITOR_ID, DEBTOR_ID, "Bearer token");

            assertThatThrownBy(() -> settlementService.confirmPayment(TRIP_ID, CREDITOR_ID, DEBTOR_ID, "Bearer token"))
                    .isInstanceOf(IllegalArgumentException.class);
        }
    }

    /**
     * Characterization test with the real {@link StaticCurrencyExchangeService}: a 100,000 VND
     * expense in a USD trip, paid by user 1 and split equally between users 1-3 the way
     * {@code ExpenseService} splits it (33,333.34 / 33,333.33 / 33,333.33). The total converts
     * to 4.00 USD, but each share rounds to 1.33, so the balances (+2.67, -1.33, -1.33) are a
     * cent off zero and user 1 is paid back 2.66 in total, one cent less than their balance.
     */
    @org.junit.jupiter.api.Nested
    class MixedCurrencyTest {

        private static final Long TRIP_ID = 1L;

        @Mock
        private TripAccessGuard tripAccessGuard;
        @Mock
        private TripMemberRepository tripMemberRepository;
        @Mock
        private ExpenseRepository expenseRepository;
        @Mock
        private ExpenseSplitRepository expenseSplitRepository;
        @Mock
        private SettlementPaymentRepository settlementPaymentRepository;
        @Mock
        private UserServiceClient userServiceClient;

        @Test
        void settle_vndExpenseInUsdTrip_convertsTotalAndSharesSeparately() {
            var currencyExchangeService = new StaticCurrencyExchangeService(new CurrencyExchangeProperties(Map.of(
                    "VND", new BigDecimal("1"),
                    "USD", new BigDecimal("25000"))));
            var settlementService = new SettlementService(tripAccessGuard, tripMemberRepository, expenseRepository,
                    expenseSplitRepository, settlementPaymentRepository, currencyExchangeService, userServiceClient);

            Trip trip = Trip.builder().id(TRIP_ID).defaultCurrency("USD").build();
            when(tripAccessGuard.requireMembership(TRIP_ID, 1L)).thenReturn(trip);
            when(tripMemberRepository.findByTripId(TRIP_ID)).thenReturn(List.of(
                    TripMember.builder().tripId(TRIP_ID).userId(1L).build(),
                    TripMember.builder().tripId(TRIP_ID).userId(2L).build(),
                    TripMember.builder().tripId(TRIP_ID).userId(3L).build()));
            when(expenseRepository.findByTripId(TRIP_ID)).thenReturn(List.of(Expense.builder().id(10L).tripId(TRIP_ID)
                    .amount(new BigDecimal("100000.00")).currency("VND").paidBy(1L).build()));
            when(expenseSplitRepository.findByExpenseId(10L)).thenReturn(List.of(
                    ExpenseSplit.builder().expenseId(10L).userId(1L).amount(new BigDecimal("33333.34")).build(),
                    ExpenseSplit.builder().expenseId(10L).userId(2L).amount(new BigDecimal("33333.33")).build(),
                    ExpenseSplit.builder().expenseId(10L).userId(3L).amount(new BigDecimal("33333.33")).build()));

            SettlementResponse response = settlementService.settle(TRIP_ID, 1L, "Bearer token");

            assertThat(response.currency()).isEqualTo("USD");
            assertThat(response.transactions())
                    .extracting(t -> t.fromUserId(), t -> t.toUserId(), t -> t.amount())
                    .containsExactly(
                            tuple(2L, 1L, new BigDecimal("1.33")),
                            tuple(3L, 1L, new BigDecimal("1.33")));
        }
    }
}
