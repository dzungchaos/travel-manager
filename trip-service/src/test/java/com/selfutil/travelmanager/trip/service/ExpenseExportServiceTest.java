package com.selfutil.travelmanager.trip.service;

import com.selfutil.travelmanager.trip.dto.response.SettlementResponse;
import com.selfutil.travelmanager.trip.dto.response.SettlementTransaction;
import com.selfutil.travelmanager.trip.entity.Expense;
import com.selfutil.travelmanager.trip.entity.ExpenseSplit;
import com.selfutil.travelmanager.trip.entity.Place;
import com.selfutil.travelmanager.trip.entity.Trip;
import com.selfutil.travelmanager.trip.entity.enums.ExpenseCategory;
import com.selfutil.travelmanager.trip.repository.ExpenseRepository;
import com.selfutil.travelmanager.trip.repository.ExpenseSplitRepository;
import com.selfutil.travelmanager.trip.repository.PlaceRepository;
import com.selfutil.travelmanager.trip.service.external.UserSummary;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.ss.usermodel.WorkbookFactory;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ExpenseExportServiceTest {

    private static final Long TRIP_ID = 1L;
    private static final Long USER_ID = 10L;
    private static final String BEARER_TOKEN = "Bearer test-token";

    @Mock
    private TripAccessGuard tripAccessGuard;
    @Mock
    private ExpenseRepository expenseRepository;
    @Mock
    private ExpenseSplitRepository expenseSplitRepository;
    @Mock
    private PlaceRepository placeRepository;
    @Mock
    private UserServiceClient userServiceClient;
    @Mock
    private SettlementService settlementService;

    private ExpenseExportService expenseExportService;

    @BeforeEach
    void setUp() {
        expenseExportService = new ExpenseExportService(
                tripAccessGuard, expenseRepository, expenseSplitRepository, placeRepository,
                userServiceClient, settlementService);

        lenient().when(tripAccessGuard.requireMembership(TRIP_ID, USER_ID))
                .thenReturn(Trip.builder().id(TRIP_ID).defaultCurrency("VND").build());
        lenient().when(userServiceClient.getUser(BEARER_TOKEN, 1L))
                .thenReturn(new UserSummary(1L, "Nguyễn Văn A", null));
        lenient().when(userServiceClient.getUser(BEARER_TOKEN, 2L))
                .thenReturn(new UserSummary(2L, "Trần Thị B", null));
    }

    @Test
    void exportExcel_writesExpenseAndSettlementSheets() throws IOException {
        Expense expense = Expense.builder()
                .id(100L).tripId(TRIP_ID).title("Ăn tối").amount(new BigDecimal("300.00")).currency("VND")
                .category(ExpenseCategory.AN_UONG).paidBy(1L).spentAt(Instant.parse("2026-09-01T12:00:00Z"))
                .placeId(7L).build();
        when(expenseRepository.findByTripId(TRIP_ID)).thenReturn(List.of(expense));

        ExpenseSplit split1 = ExpenseSplit.builder().id(1L).expenseId(100L).userId(1L).amount(new BigDecimal("150.00")).build();
        ExpenseSplit split2 = ExpenseSplit.builder().id(2L).expenseId(100L).userId(2L).amount(new BigDecimal("150.00")).build();
        when(expenseSplitRepository.findByTripId(TRIP_ID)).thenReturn(List.of(split1, split2));

        Place place = Place.builder().id(7L).tripId(TRIP_ID).name("Nhà hàng ABC").build();
        when(placeRepository.findByTripId(TRIP_ID)).thenReturn(List.of(place));

        SettlementResponse settlement = new SettlementResponse("VND",
                List.of(new SettlementTransaction(2L, "Trần Thị B", 1L, "Nguyễn Văn A", new BigDecimal("150.00"))));
        when(settlementService.settle(TRIP_ID, USER_ID, BEARER_TOKEN)).thenReturn(settlement);

        byte[] content = expenseExportService.exportExcel(TRIP_ID, USER_ID, BEARER_TOKEN);

        assertThat(content).isNotEmpty();
        try (Workbook workbook = WorkbookFactory.create(new ByteArrayInputStream(content))) {
            assertThat(workbook.getNumberOfSheets()).isEqualTo(2);

            Sheet expenseSheet = workbook.getSheet("Chi tiêu");
            assertThat(expenseSheet).isNotNull();
            Row expenseHeader = expenseSheet.getRow(0);
            assertThat(expenseHeader.getCell(1).getStringCellValue()).isEqualTo("Tên khoản chi");
            Row expenseRow = expenseSheet.getRow(1);
            assertThat(expenseRow.getCell(1).getStringCellValue()).isEqualTo("Ăn tối");
            assertThat(expenseRow.getCell(2).getNumericCellValue()).isEqualTo(300.00);
            assertThat(expenseRow.getCell(4).getStringCellValue()).isEqualTo("Ăn uống");
            assertThat(expenseRow.getCell(5).getStringCellValue()).isEqualTo("Nguyễn Văn A");
            assertThat(expenseRow.getCell(6).getStringCellValue()).contains("Nguyễn Văn A", "Trần Thị B");
            assertThat(expenseRow.getCell(7).getStringCellValue()).isEqualTo("Nhà hàng ABC");

            Sheet settlementSheet = workbook.getSheet("Công nợ");
            assertThat(settlementSheet).isNotNull();
            Row settlementRow = settlementSheet.getRow(1);
            assertThat(settlementRow.getCell(0).getStringCellValue()).isEqualTo("Trần Thị B");
            assertThat(settlementRow.getCell(1).getStringCellValue()).isEqualTo("Nguyễn Văn A");
            assertThat(settlementRow.getCell(2).getNumericCellValue()).isEqualTo(150.00);
        }
    }

    @Test
    void exportExcel_titleLooksLikeFormula_isEscapedWithLeadingQuote() throws IOException {
        Expense expense = Expense.builder()
                .id(101L).tripId(TRIP_ID).title("=cmd|'/c calc'!A1").amount(new BigDecimal("10.00")).currency("VND")
                .category(ExpenseCategory.KHAC).paidBy(1L).spentAt(Instant.parse("2026-09-01T12:00:00Z"))
                .build();
        when(expenseRepository.findByTripId(TRIP_ID)).thenReturn(List.of(expense));
        when(expenseSplitRepository.findByTripId(TRIP_ID)).thenReturn(List.of());
        when(placeRepository.findByTripId(TRIP_ID)).thenReturn(List.of());
        when(settlementService.settle(TRIP_ID, USER_ID, BEARER_TOKEN)).thenReturn(new SettlementResponse("VND", List.of()));

        byte[] content = expenseExportService.exportExcel(TRIP_ID, USER_ID, BEARER_TOKEN);

        try (Workbook workbook = WorkbookFactory.create(new ByteArrayInputStream(content))) {
            Row expenseRow = workbook.getSheet("Chi tiêu").getRow(1);
            // A raw "=..." cell value would be re-interpreted as a formula by Excel/LibreOffice —
            // the leading single quote forces it to render as literal text instead.
            assertThat(expenseRow.getCell(1).getStringCellValue()).startsWith("'=cmd");
        }
    }
}
