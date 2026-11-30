import * as Crypto from "expo-crypto";
import type { FinanceCategory, FinanceTransaction, TransactionKind } from "./types";

/**
 * Builders for locally-created rows. Kept as pure functions (no storage, no React) so the rules
 * that make a row syncable — a client-generated id, a device timestamp, the pending flag — live
 * in one place instead of being re-derived at every call site.
 */

export interface TransactionInput {
  kind: TransactionKind;
  amount: number;
  currency: string;
  categoryId: string | null;
  occurredAt?: string;
  note?: string | null;
}

/** UUIDv4 from expo-crypto rather than Math.random, so ids stay collision-safe across devices
 * merging into the same account. */
function newId(): string {
  return Crypto.randomUUID();
}

/** Builds a brand-new transaction row (fresh client-generated `id`, `pendingSync: true`), ready to
 * pass to `storage/financeLocalStore.ts`'s `saveTransaction`. Called by `FinanceContext.createTransaction`. */
export function newTransaction(input: TransactionInput): FinanceTransaction {
  const now = new Date().toISOString();
  return {
    id: newId(),
    kind: input.kind,
    amount: input.amount,
    currency: input.currency,
    categoryId: input.categoryId,
    occurredAt: input.occurredAt ?? now,
    note: input.note ?? null,
    clientUpdatedAt: now,
    deletedAt: null,
    // Always starts pending: the row exists only on this device until a sync says otherwise.
    pendingSync: true,
  };
}

/** Applies an edit to an existing transaction, preserving its `id` (so the server updates the same
 * row rather than seeing a new one) while bumping `clientUpdatedAt` and re-flagging `pendingSync`.
 * Called by `FinanceContext.editTransaction`. */
export function updatedTransaction(
  existing: FinanceTransaction,
  input: TransactionInput
): FinanceTransaction {
  return {
    ...existing,
    kind: input.kind,
    amount: input.amount,
    currency: input.currency,
    categoryId: input.categoryId,
    occurredAt: input.occurredAt ?? existing.occurredAt,
    note: input.note ?? null,
    clientUpdatedAt: new Date().toISOString(),
    pendingSync: true,
  };
}

/** Builds a brand-new category row, same identity/pending rules as {@link newTransaction}. Called
 * by `CategoryManagerScreen` when creating (as opposed to editing) a category. */
export function newCategory(input: {
  name: string;
  kind: TransactionKind;
  icon?: string | null;
}): FinanceCategory {
  return {
    id: newId(),
    name: input.name,
    kind: input.kind,
    icon: input.icon ?? null,
    clientUpdatedAt: new Date().toISOString(),
    deletedAt: null,
    pendingSync: true,
  };
}
