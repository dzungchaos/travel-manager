import type { ExpenseCategory } from "../api/expenseApi";

/** Every trip-expense category with its Vietnamese label, in the order shown throughout the UI
 * (category chips, filter bars, the expense-form menu). Single source of truth for
 * {@link categoryLabel}'s lookup table below. */
export const EXPENSE_CATEGORIES: { value: ExpenseCategory; label: string }[] = [
  { value: "DICH_VU", label: "Dịch vụ" },
  { value: "AN_UONG", label: "Ăn uống" },
  { value: "DI_LAI", label: "Đi lại" },
  { value: "VE_VAO_CONG", label: "Vé vào cổng" },
  { value: "NOI_O", label: "Nơi ở" },
  { value: "KHAC", label: "Khác" },
];

const LABEL_BY_VALUE: Record<string, string> = Object.fromEntries(
  EXPENSE_CATEGORIES.map((c) => [c.value, c.label])
);

/** Vietnamese label for an `ExpenseCategory` value, or the raw value itself if it's not one of
 * the known categories (defensive — should not happen against a well-behaved backend) and `""`
 * for a falsy input. Used by `ExpenseCard` and `ExpenseFormScreen`'s category menu button. */
export function categoryLabel(value?: string | null): string {
  if (!value) return "";
  return LABEL_BY_VALUE[value] ?? value;
}
