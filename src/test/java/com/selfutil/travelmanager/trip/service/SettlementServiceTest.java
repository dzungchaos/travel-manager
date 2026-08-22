package com.selfutil.travelmanager.trip.service;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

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
}
