import axiosClient from "../../../api/axiosClient";
import type { FinanceCategory, FinanceTransaction, TransactionKind } from "../types";

/**
 * Wire format for the sync endpoint. Deliberately separate from the local types: the server does
 * not know about `pendingSync` (a local-only concept) and names the edit timestamp `updatedAt`.
 */
interface CategoryPayload {
  id: string;
  name: string;
  kind: TransactionKind;
  icon: string | null;
  updatedAt: string;
  deletedAt: string | null;
}

interface TransactionPayload {
  id: string;
  kind: TransactionKind;
  amount: number;
  currency: string;
  categoryId: string | null;
  occurredAt: string;
  note: string | null;
  updatedAt: string;
  deletedAt: string | null;
}

export interface SyncResult {
  syncedAt: string;
  categories: FinanceCategory[];
  transactions: FinanceTransaction[];
}

function toCategoryPayload(category: FinanceCategory): CategoryPayload {
  return {
    id: category.id,
    name: category.name,
    kind: category.kind,
    icon: category.icon,
    updatedAt: category.clientUpdatedAt,
    deletedAt: category.deletedAt,
  };
}

function toTransactionPayload(transaction: FinanceTransaction): TransactionPayload {
  return {
    id: transaction.id,
    kind: transaction.kind,
    amount: transaction.amount,
    currency: transaction.currency,
    categoryId: transaction.categoryId,
    occurredAt: transaction.occurredAt,
    note: transaction.note,
    updatedAt: transaction.clientUpdatedAt,
    deletedAt: transaction.deletedAt,
  };
}

/** Server responses omit null fields (Jackson `non_null`), hence the `?? null` defaults. */
function fromCategoryPayload(payload: Partial<CategoryPayload> & { id: string }): FinanceCategory {
  return {
    id: payload.id,
    name: payload.name ?? "",
    kind: payload.kind ?? "EXPENSE",
    icon: payload.icon ?? null,
    clientUpdatedAt: payload.updatedAt ?? new Date().toISOString(),
    deletedAt: payload.deletedAt ?? null,
    pendingSync: false,
  };
}

function fromTransactionPayload(payload: Partial<TransactionPayload> & { id: string }): FinanceTransaction {
  return {
    id: payload.id,
    kind: payload.kind ?? "EXPENSE",
    amount: payload.amount ?? 0,
    currency: payload.currency ?? "VND",
    categoryId: payload.categoryId ?? null,
    occurredAt: payload.occurredAt ?? new Date().toISOString(),
    note: payload.note ?? null,
    clientUpdatedAt: payload.updatedAt ?? new Date().toISOString(),
    deletedAt: payload.deletedAt ?? null,
    pendingSync: false,
  };
}

/**
 * One sync round-trip. This is the only finance endpoint the app calls: the plain CRUD endpoints
 * exist for other clients (and for testing), but going through sync for everything means there is
 * exactly one code path to reason about, online or off.
 */
export async function sync(params: {
  lastSyncedAt: string | null;
  categories: FinanceCategory[];
  transactions: FinanceTransaction[];
  signal?: AbortSignal;
}): Promise<SyncResult> {
  const response = await axiosClient.post(
    "/api/v1/finance/sync",
    {
      lastSyncedAt: params.lastSyncedAt,
      categories: params.categories.map(toCategoryPayload),
      transactions: params.transactions.map(toTransactionPayload),
    },
    { signal: params.signal }
  );

  return {
    syncedAt: response.data.syncedAt,
    categories: (response.data.categories ?? []).map(fromCategoryPayload),
    transactions: (response.data.transactions ?? []).map(fromTransactionPayload),
  };
}
