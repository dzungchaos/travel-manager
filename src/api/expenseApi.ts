import axiosClient from "./axiosClient";

export type ExpenseCategory = "DICH_VU" | "AN_UONG" | "DI_LAI" | "VE_VAO_CONG" | "NOI_O" | "KHAC";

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

export function listExpenses(
  tripId: number,
  filter: { category?: ExpenseCategory; fromDate?: string; toDate?: string } = {}
) {
  return axiosClient
    .get<Expense[]>(`/api/v1/trips/${tripId}/expenses`, { params: filter })
    .then((res) => res.data);
}

export function createExpense(tripId: number, input: CreateExpenseInput) {
  return axiosClient.post<Expense>(`/api/v1/trips/${tripId}/expenses`, input).then((res) => res.data);
}
