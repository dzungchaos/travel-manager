import type { ExpenseCategory } from "../api/expenseApi";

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

export function categoryLabel(value?: string | null): string {
  if (!value) return "";
  return LABEL_BY_VALUE[value] ?? value;
}
