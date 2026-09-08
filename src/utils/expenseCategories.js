/**
 * The fixed set of trip-expense categories (matches `trip-service`'s `Expense.category` enum —
 * docs/CLAUDE.md §7). Used to build antd `Select`/`Radio` options in `ExpenseForm` and
 * `ExpenseFilterBar`. Not user-editable (unlike personal-finance categories in `financeApi.js`,
 * which are per-user and CRUD-able) — trip expense categories are a fixed, shared taxonomy.
 */
export const EXPENSE_CATEGORIES = [
  { value: "DICH_VU", label: "Dịch vụ" },
  { value: "AN_UONG", label: "Ăn uống" },
  { value: "DI_LAI", label: "Đi lại" },
  { value: "VE_VAO_CONG", label: "Vé vào cổng" },
  { value: "NOI_O", label: "Nơi ở" },
  { value: "KHAC", label: "Khác" },
];

const LABEL_BY_VALUE = Object.fromEntries(EXPENSE_CATEGORIES.map((c) => [c.value, c.label]));

/**
 * Looks up the Vietnamese display label for an expense category enum value. Used by
 * `ExpenseList` to render each expense's category tag.
 * @param {string} value - one of `EXPENSE_CATEGORIES`' `value`s (e.g. `"AN_UONG"`).
 * @returns {string} The label, or `value` itself if unrecognized (defensive fallback in case the
 *   backend ever adds a category value this list hasn't been updated for yet).
 */
export function categoryLabel(value) {
  return LABEL_BY_VALUE[value] ?? value;
}
