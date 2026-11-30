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
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellStyle;
import org.apache.poi.ss.usermodel.Font;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Layer: service. Excel export for a trip's expenses (docs/API.md "Export"). Google Sheets
 * export (when the user supplies a Drive folder link instead) is a deferred follow-up — it
 * needs a Google Cloud service account that hasn't been set up yet (trip-service/CLAUDE.md §7.2).
 */
@Service
public class ExpenseExportService {

    private static final DateTimeFormatter DATE_TIME_FORMAT =
            DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm").withZone(ZoneOffset.UTC);

    /** Vietnamese display labels for each {@link ExpenseCategory}, used only in the exported sheet header/values (the API itself always returns the raw enum name). */
    private static final Map<ExpenseCategory, String> CATEGORY_LABELS = new EnumMap<>(ExpenseCategory.class);
    static {
        CATEGORY_LABELS.put(ExpenseCategory.DICH_VU, "Dịch vụ");
        CATEGORY_LABELS.put(ExpenseCategory.AN_UONG, "Ăn uống");
        CATEGORY_LABELS.put(ExpenseCategory.DI_LAI, "Đi lại");
        CATEGORY_LABELS.put(ExpenseCategory.VE_VAO_CONG, "Vé vào cổng");
        CATEGORY_LABELS.put(ExpenseCategory.NOI_O, "Nơi ở");
        CATEGORY_LABELS.put(ExpenseCategory.KHAC, "Khác");
    }

    private final TripAccessGuard tripAccessGuard;
    private final ExpenseRepository expenseRepository;
    private final ExpenseSplitRepository expenseSplitRepository;
    private final PlaceRepository placeRepository;
    private final UserServiceClient userServiceClient;
    private final SettlementService settlementService;

    public ExpenseExportService(TripAccessGuard tripAccessGuard,
                                 ExpenseRepository expenseRepository,
                                 ExpenseSplitRepository expenseSplitRepository,
                                 PlaceRepository placeRepository,
                                 UserServiceClient userServiceClient,
                                 SettlementService settlementService) {
        this.tripAccessGuard = tripAccessGuard;
        this.expenseRepository = expenseRepository;
        this.expenseSplitRepository = expenseSplitRepository;
        this.placeRepository = placeRepository;
        this.userServiceClient = userServiceClient;
        this.settlementService = settlementService;
    }

    /**
     * Called by {@code GET /api/v1/trips/{tripId}/expenses/export} (the "Xuất Excel" button
     * in web-app's TripDetailPage "Chi tiêu" tab / mobile-app's ExpenseListScreen). Builds a
     * two-sheet {@code .xlsx} workbook: "Chi tiêu" (every expense, oldest first, with its
     * split breakdown) via {@link #writeExpenseSheet}, and "Công nợ" (the same minimized
     * settlement {@link SettlementService#settle} would return) via
     * {@link #writeSettlementSheet} — reusing {@code SettlementService} rather than
     * recomputing debts independently, so the export always agrees with the live settlement view.
     *
     * @param tripId      the trip to export
     * @param userId      the caller's user id, from their JWT — must be a trip member
     * @param bearerToken the caller's raw {@code Authorization} header value, forwarded to
     *                    user-service for every display name needed in the sheets
     * @return the {@code .xlsx} file content as raw bytes
     * @throws com.selfutil.travelmanager.trip.exception.TripNotFoundException if the trip
     *         doesn't exist or the caller isn't a member
     * @throws UncheckedIOException if writing the in-memory workbook fails (should not
     *         normally happen — no real I/O is involved, only an in-memory buffer)
     */
    @Transactional(readOnly = true)
    public byte[] exportExcel(Long tripId, Long userId, String bearerToken) {
        Trip trip = tripAccessGuard.requireMembership(tripId, userId);

        List<Expense> expenses = expenseRepository.findByTripId(tripId).stream()
                .sorted(Comparator.comparing(Expense::getSpentAt))
                .toList();
        Map<Long, List<ExpenseSplit>> splitsByExpenseId = expenseSplitRepository.findByTripId(tripId).stream()
                .collect(Collectors.groupingBy(ExpenseSplit::getExpenseId));
        Map<Long, String> placeNames = placeRepository.findByTripId(tripId).stream()
                .collect(Collectors.toMap(Place::getId, p -> sanitizeForExcel(p.getName())));
        Map<Long, String> displayNames = resolveDisplayNames(bearerToken, expenses, splitsByExpenseId);
        SettlementResponse settlement = settlementService.settle(tripId, userId, bearerToken);

        try (Workbook workbook = new XSSFWorkbook()) {
            writeExpenseSheet(workbook, expenses, splitsByExpenseId, placeNames, displayNames);
            writeSettlementSheet(workbook, settlement);

            ByteArrayOutputStream out = new ByteArrayOutputStream();
            workbook.write(out);
            return out.toByteArray();
        } catch (IOException e) {
            throw new UncheckedIOException("Không thể tạo file Excel", e);
        }
    }

    /**
     * Resolves every distinct user referenced across {@code expenses} (as payer or split
     * participant) to a sanitized display name in one pass, rather than one user-service
     * call per expense row — the same payer/participant typically recurs across many
     * expenses in a trip. Falls back to {@code "#<id>"} if user-service returned no summary
     * for that id.
     */
    private Map<Long, String> resolveDisplayNames(String bearerToken, List<Expense> expenses,
                                                    Map<Long, List<ExpenseSplit>> splitsByExpenseId) {
        Set<Long> userIds = new LinkedHashSet<>();
        for (Expense expense : expenses) {
            userIds.add(expense.getPaidBy());
            splitsByExpenseId.getOrDefault(expense.getId(), List.of())
                    .forEach(split -> userIds.add(split.getUserId()));
        }
        return userIds.stream().collect(Collectors.toMap(
                id -> id,
                id -> {
                    UserSummary summary = userServiceClient.getUser(bearerToken, id);
                    return sanitizeForExcel(summary != null ? summary.displayName() : ("#" + id));
                }));
    }

    /** Writes the "Chi tiêu" sheet: one header row plus one row per expense (date, title, amount, currency, category label, payer, split breakdown, place name). */
    private void writeExpenseSheet(Workbook workbook, List<Expense> expenses,
                                    Map<Long, List<ExpenseSplit>> splitsByExpenseId,
                                    Map<Long, String> placeNames, Map<Long, String> displayNames) {
        Sheet sheet = workbook.createSheet("Chi tiêu");
        CellStyle headerStyle = headerStyle(workbook);

        String[] headers = {"Ngày", "Tên khoản chi", "Số tiền", "Tiền tệ", "Danh mục", "Người trả", "Chia cho", "Địa điểm"};
        Row headerRow = sheet.createRow(0);
        for (int i = 0; i < headers.length; i++) {
            Cell cell = headerRow.createCell(i);
            cell.setCellValue(headers[i]);
            cell.setCellStyle(headerStyle);
        }

        int rowIndex = 1;
        for (Expense expense : expenses) {
            Row row = sheet.createRow(rowIndex++);
            row.createCell(0).setCellValue(DATE_TIME_FORMAT.format(expense.getSpentAt()));
            row.createCell(1).setCellValue(sanitizeForExcel(expense.getTitle()));
            row.createCell(2).setCellValue(expense.getAmount().doubleValue());
            row.createCell(3).setCellValue(expense.getCurrency());
            row.createCell(4).setCellValue(CATEGORY_LABELS.getOrDefault(expense.getCategory(), expense.getCategory().name()));
            row.createCell(5).setCellValue(displayNames.getOrDefault(expense.getPaidBy(), "#" + expense.getPaidBy()));
            row.createCell(6).setCellValue(formatSplits(splitsByExpenseId.getOrDefault(expense.getId(), List.of()), displayNames));
            row.createCell(7).setCellValue(expense.getPlaceId() != null ? placeNames.getOrDefault(expense.getPlaceId(), "") : "");
        }

        for (int i = 0; i < headers.length; i++) {
            sheet.autoSizeColumn(i);
        }
    }

    /** Renders one expense's split breakdown as {@code "Name1: amount1, Name2: amount2, ..."}, sorted by user id for deterministic output. */
    private String formatSplits(List<ExpenseSplit> splits, Map<Long, String> displayNames) {
        return splits.stream()
                .sorted(Comparator.comparing(ExpenseSplit::getUserId))
                .map(s -> "%s: %s".formatted(displayNames.getOrDefault(s.getUserId(), "#" + s.getUserId()), s.getAmount()))
                .collect(Collectors.joining(", "));
    }

    /** Writes the "Công nợ" sheet: one header row plus one row per minimized settlement transaction (debtor, creditor, amount). */
    private void writeSettlementSheet(Workbook workbook, SettlementResponse settlement) {
        Sheet sheet = workbook.createSheet("Công nợ");
        CellStyle headerStyle = headerStyle(workbook);

        String[] headers = {"Người nợ", "Người được trả", "Số tiền (" + settlement.currency() + ")"};
        Row headerRow = sheet.createRow(0);
        for (int i = 0; i < headers.length; i++) {
            Cell cell = headerRow.createCell(i);
            cell.setCellValue(headers[i]);
            cell.setCellStyle(headerStyle);
        }

        int rowIndex = 1;
        for (SettlementTransaction transaction : settlement.transactions()) {
            Row row = sheet.createRow(rowIndex++);
            row.createCell(0).setCellValue(sanitizeForExcel(transaction.fromDisplayName()));
            row.createCell(1).setCellValue(sanitizeForExcel(transaction.toDisplayName()));
            row.createCell(2).setCellValue(transaction.amount().doubleValue());
        }

        for (int i = 0; i < headers.length; i++) {
            sheet.autoSizeColumn(i);
        }
    }

    /**
     * Neutralizes CSV/formula injection: Excel (and most spreadsheet software) treats a cell
     * whose text starts with =, +, -, or @ as a formula to evaluate, even in a plain .xlsx —
     * a value like {@code =cmd|'/c calc'!A1} typed as an expense title would otherwise execute
     * when the exported file is opened. Prefixing with a single quote forces Excel to treat it
     * as literal text. Applied to every user-controlled string written into a cell (expense
     * title, place name, display name from user profile).
     *
     * @param value the raw string to write into a cell, or {@code null}
     * @return {@code value} unchanged, unless it starts with {@code =}, {@code +}, {@code -}
     *         or {@code @}, in which case a leading {@code '} is prepended; {@code null}/empty pass through unchanged
     */
    private static String sanitizeForExcel(String value) {
        if (value != null && !value.isEmpty() && "=+-@".indexOf(value.charAt(0)) >= 0) {
            return "'" + value;
        }
        return value;
    }

    /** Builds the bold header-row cell style shared by both sheets. */
    private CellStyle headerStyle(Workbook workbook) {
        Font boldFont = workbook.createFont();
        boldFont.setBold(true);
        CellStyle style = workbook.createCellStyle();
        style.setFont(boldFont);
        return style;
    }
}
