package com.selfutil.travelmanager.trip.entity.enums;

/**
 * The fixed set of expense categories (docs/CLAUDE.md §6.4). Selectable by the user on
 * expense creation, or auto-suggested by {@code ExpenseCategorySuggestionService} from the
 * expense title when omitted — always editable afterward by the user, since the suggestion
 * is only a starting guess. Persisted by name ({@code @Enumerated(EnumType.STRING)}), and
 * the same names are the keys expected in {@code category-keywords.yml}.
 */
public enum ExpenseCategory {
    /** Dịch vụ — services (tours, guides, laundry, etc.). */
    DICH_VU,
    /** Ăn uống — food and drink. */
    AN_UONG,
    /** Đi lại — transportation (taxi, Grab, bus, flights, fuel). */
    DI_LAI,
    /** Vé vào cổng — entrance/admission tickets. */
    VE_VAO_CONG,
    /** Nơi ở — lodging (hotel, homestay). */
    NOI_O,
    /** Khác — everything else; also the default when no category is chosen and no keyword matches. */
    KHAC
}
