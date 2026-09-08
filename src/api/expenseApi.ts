import axiosClient from "./axiosClient";

/** DICH_VU = Dịch vụ, AN_UONG = Ăn uống, DI_LAI = Đi lại, VE_VAO_CONG = Vé vào cổng,
 * NOI_O = Nơi ở, KHAC = Khác (the default when none is chosen or auto-suggested — see
 * mobile-app/CLAUDE.md §5 and `utils/expenseCategories.ts` for the Vietnamese labels). */
export type ExpenseCategory = "DICH_VU" | "AN_UONG" | "DI_LAI" | "VE_VAO_CONG" | "NOI_O" | "KHAC";

/** One member's share of an expense's `amount`, in the expense's own `currency`. */
export interface ExpenseSplit {
  userId: number;
  amount: number;
}

export interface Expense {
  id: number;
  tripId: number;
  title: string;
  amount: number;
  currency: string;
  category: ExpenseCategory;
  paidBy: number;
  spentAt: string;
  placeId?: number;
  splits: ExpenseSplit[];
  createdAt: string;
}

/**
 * Body for {@link createExpense}. `category` omitted lets the server auto-suggest one from
 * keywords in `title` (falls back to `"KHAC"`). Split is either equal — `participantUserIds`
 * omitted/empty means "split equally among every trip member" — or custom via `splits` (server
 * validates the amounts sum to `amount`). `placeId` links an existing place; `newPlace` creates one
 * inline instead — never both, `ExpenseFormScreen` only ever sends one or neither.
 */
export interface CreateExpenseInput {
  title: string;
  amount: number;
  currency: string;
  category?: ExpenseCategory;
  paidBy: number;
  participantUserIds?: number[];
  splits?: ExpenseSplit[];
  spentAt?: string;
  placeId?: number;
  newPlace?: { name: string; note?: string; googleMapsUrl: string };
}

/**
 * `GET /api/v1/trips/{tripId}/expenses` — lists a trip's expenses, optionally filtered by category
 * and/or spent-at date range. Called from `useExpenses` (used by `ExpenseListScreen`).
 */
export function listExpenses(
  tripId: number,
  filter: { category?: ExpenseCategory; fromDate?: string; toDate?: string } = {}
) {
  return axiosClient
    .get<Expense[]>(`/api/v1/trips/${tripId}/expenses`, { params: filter })
    .then((res) => res.data);
}

/**
 * `POST /api/v1/trips/{tripId}/expenses` — creates an expense. Called from
 * `ExpenseFormScreen`'s submit handler after the form assembles either `splits` or
 * `participantUserIds` (see {@link CreateExpenseInput}) and, if a place is attached, either
 * `placeId` or `newPlace`.
 */
export function createExpense(tripId: number, input: CreateExpenseInput) {
  return axiosClient.post<Expense>(`/api/v1/trips/${tripId}/expenses`, input).then((res) => res.data);
}
