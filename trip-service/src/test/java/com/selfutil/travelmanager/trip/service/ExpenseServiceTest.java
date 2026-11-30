package com.selfutil.travelmanager.trip.service;

import com.selfutil.travelmanager.trip.dto.request.CreateExpenseRequest;
import com.selfutil.travelmanager.trip.dto.request.CreatePlaceRequest;
import com.selfutil.travelmanager.trip.dto.request.ExpenseSplitRequest;
import com.selfutil.travelmanager.trip.dto.response.ExpenseResponse;
import com.selfutil.travelmanager.trip.entity.Expense;
import com.selfutil.travelmanager.trip.entity.ExpenseSplit;
import com.selfutil.travelmanager.trip.entity.Place;
import com.selfutil.travelmanager.trip.entity.TripMember;
import com.selfutil.travelmanager.trip.entity.enums.ExpenseCategory;
import com.selfutil.travelmanager.trip.entity.enums.PlaceSource;
import com.selfutil.travelmanager.trip.exception.InvalidExpenseSplitException;
import com.selfutil.travelmanager.trip.repository.ExpenseRepository;
import com.selfutil.travelmanager.trip.repository.ExpenseSplitRepository;
import com.selfutil.travelmanager.trip.repository.TripMemberRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ExpenseServiceTest {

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
    private ExpenseCategorySuggestionService categorySuggestionService;
    @Mock
    private PlaceService placeService;

    private ExpenseService expenseService;

    @BeforeEach
    void setUp() {
        expenseService = new ExpenseService(tripAccessGuard, tripMemberRepository, expenseRepository,
                expenseSplitRepository, categorySuggestionService, placeService);

        lenient().when(tripMemberRepository.findByTripId(TRIP_ID)).thenReturn(List.of(
                member(1L), member(2L), member(3L)));
        lenient().when(expenseRepository.save(any(Expense.class))).thenAnswer(inv -> {
            Expense e = inv.getArgument(0);
            e.setId(100L);
            return e;
        });
        lenient().when(expenseSplitRepository.saveAll(any())).thenAnswer(inv -> inv.getArgument(0));
    }

    @Test
    void createExpense_customSplitMatchingAmount_succeeds() {
        var request = new CreateExpenseRequest(
                "Ăn tối", new BigDecimal("300.00"), "vnd", null, 1L, null,
                List.of(new ExpenseSplitRequest(1L, new BigDecimal("100.00")),
                        new ExpenseSplitRequest(2L, new BigDecimal("100.00")),
                        new ExpenseSplitRequest(3L, new BigDecimal("100.00"))),
                null, null, null);
        when(categorySuggestionService.suggest("Ăn tối")).thenReturn(ExpenseCategory.AN_UONG);

        ExpenseResponse response = expenseService.createExpense(TRIP_ID, 1L, request);

        assertThat(response.splits()).hasSize(3);
        assertThat(response.splits().stream().map(s -> s.amount()).reduce(BigDecimal.ZERO, BigDecimal::add))
                .isEqualByComparingTo("300.00");
        assertThat(response.currency()).isEqualTo("VND");
    }

    @Test
    void createExpense_customSplitMismatchingAmount_throws() {
        var request = new CreateExpenseRequest(
                "Ăn tối", new BigDecimal("300.00"), "VND", ExpenseCategory.AN_UONG, 1L, null,
                List.of(new ExpenseSplitRequest(1L, new BigDecimal("100.00")),
                        new ExpenseSplitRequest(2L, new BigDecimal("100.00"))),
                null, null, null);

        assertThatThrownBy(() -> expenseService.createExpense(TRIP_ID, 1L, request))
                .isInstanceOf(InvalidExpenseSplitException.class);
    }

    @Test
    void createExpense_equalSplitAllMembers_dividesAmountAcrossEveryone() {
        // 100.00 / 3 members -> 33.34 + 33.33 + 33.33 (leftover cent to the first participant)
        var request = new CreateExpenseRequest(
                "Taxi", new BigDecimal("100.00"), "VND", ExpenseCategory.DI_LAI, 1L, null, null, null, null, null);

        ExpenseResponse response = expenseService.createExpense(TRIP_ID, 1L, request);

        assertThat(response.splits()).hasSize(3);
        assertThat(response.splits().stream().map(s -> s.amount()).reduce(BigDecimal.ZERO, BigDecimal::add))
                .isEqualByComparingTo("100.00");
        assertThat(response.splits()).extracting(s -> s.amount())
                .containsExactlyInAnyOrder(new BigDecimal("33.34"), new BigDecimal("33.33"), new BigDecimal("33.33"));
    }

    @Test
    void createExpense_equalSplitWithParticipantSubset_onlyChargesThoseParticipants() {
        var request = new CreateExpenseRequest(
                "Vé bảo tàng", new BigDecimal("50.00"), "VND", ExpenseCategory.VE_VAO_CONG, 1L,
                List.of(1L, 2L), null, null, null, null);

        ExpenseResponse response = expenseService.createExpense(TRIP_ID, 1L, request);

        assertThat(response.splits()).extracting(s -> s.userId()).containsExactlyInAnyOrder(1L, 2L);
    }

    @Test
    void createExpense_paidByNotTripMember_throws() {
        var request = new CreateExpenseRequest(
                "Ăn tối", new BigDecimal("100.00"), "VND", ExpenseCategory.AN_UONG, 99L, null, null, null, null, null);

        assertThatThrownBy(() -> expenseService.createExpense(TRIP_ID, 1L, request))
                .isInstanceOf(InvalidExpenseSplitException.class);
    }

    @Test
    void createExpense_categoryOmitted_usesSuggestionService() {
        var request = new CreateExpenseRequest(
                "Grab về khách sạn", new BigDecimal("60.00"), "VND", null, 1L, null, null, null, null, null);
        when(categorySuggestionService.suggest("Grab về khách sạn")).thenReturn(ExpenseCategory.DI_LAI);

        ExpenseResponse response = expenseService.createExpense(TRIP_ID, 1L, request);

        assertThat(response.category()).isEqualTo(ExpenseCategory.DI_LAI);
    }

    @Test
    void createExpense_spentAtOmitted_defaultsToNow() {
        var request = new CreateExpenseRequest(
                "Ăn trưa", new BigDecimal("40.00"), "VND", ExpenseCategory.AN_UONG, 1L, null, null, null, null, null);

        ExpenseResponse response = expenseService.createExpense(TRIP_ID, 1L, request);

        assertThat(response.spentAt()).isNotNull();
    }

    @Test
    void createExpense_withNewPlace_createsPlaceFromExpenseAndLinksIt() {
        var newPlace = new CreatePlaceRequest("Khách sạn ABC", null, "https://maps.example.com/abc");
        var request = new CreateExpenseRequest(
                "Đặt phòng", new BigDecimal("500.00"), "VND", ExpenseCategory.NOI_O, 1L, null, null, null, null, newPlace);
        Place created = Place.builder().id(55L).tripId(TRIP_ID).createdFrom(PlaceSource.EXPENSE).build();
        when(placeService.createFromExpense(TRIP_ID, newPlace)).thenReturn(created);

        ExpenseResponse response = expenseService.createExpense(TRIP_ID, 1L, request);

        assertThat(response.placeId()).isEqualTo(55L);
    }

    @Test
    void createExpense_withExistingPlaceId_validatesAndLinksIt() {
        var request = new CreateExpenseRequest(
                "Vé vào cổng", new BigDecimal("20.00"), "VND", ExpenseCategory.VE_VAO_CONG, 1L, null, null, null, 7L, null);
        Place existing = Place.builder().id(7L).tripId(TRIP_ID).createdFrom(PlaceSource.MANUAL).build();
        when(placeService.requirePlace(TRIP_ID, 7L)).thenReturn(existing);

        ExpenseResponse response = expenseService.createExpense(TRIP_ID, 1L, request);

        assertThat(response.placeId()).isEqualTo(7L);
    }

    private static TripMember member(Long userId) {
        return TripMember.builder().tripId(TRIP_ID).userId(userId).build();
    }
}
