/**
 * Shared shapes for the personal finance feature. Kept free of any React, SQLite or axios import
 * so both the local store and the API client can depend on them without depending on each other.
 */

export type TransactionKind = "INCOME" | "EXPENSE";

/** Fields every synced row carries, mirroring the server's SyncableEntity. */
export interface SyncMetadata {
  /** Client-generated UUID — a row created offline already has its final identity. */
  id: string;
  /** Device clock at the time of the edit; settles last-write-wins during sync. */
  clientUpdatedAt: string;
  /** ISO timestamp when soft-deleted, or null. */
  deletedAt: string | null;
  /** Local-only: true when this row has changes the server hasn't accepted yet. */
  pendingSync: boolean;
}

export interface FinanceCategory extends SyncMetadata {
  name: string;
  kind: TransactionKind;
  /** MaterialCommunityIcons name. */
  icon: string | null;
}

export interface FinanceTransaction extends SyncMetadata {
  kind: TransactionKind;
  amount: number;
  currency: string;
  categoryId: string | null;
  /** ISO timestamp of when the money actually moved. */
  occurredAt: string;
  note: string | null;
}

export interface TransactionFilter {
  from?: string;
  to?: string;
  kind?: TransactionKind;
  categoryId?: string;
}

/** Aggregated numbers for the statistics screen. Computed locally from the same rows the list
 * screen shows, so the figures stay correct while offline. */
export interface CurrencyTotal {
  currency: string;
  income: number;
  expense: number;
  net: number;
}

export interface CategoryBreakdown {
  categoryId: string | null;
  categoryName: string;
  icon: string | null;
  kind: TransactionKind;
  currency: string;
  total: number;
  /** 0–100, share of the same kind + currency. */
  percentage: number;
}

export interface FinanceSummary {
  totals: CurrencyTotal[];
  byCategory: CategoryBreakdown[];
}
