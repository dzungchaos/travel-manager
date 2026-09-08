import type * as SQLite from "expo-sqlite";
import { getFinanceDatabase } from "./financeDatabase";
import type {
  FinanceCategory,
  FinanceTransaction,
  TransactionFilter,
  TransactionKind,
} from "../types";

/**
 * All reads and writes the finance UI performs, against the local SQLite database.
 *
 * This is the app's source of truth: screens call these functions directly and never wait on the
 * network, which is what makes the feature work identically with or without a connection. The
 * sync engine (../sync/financeSyncService) is the only other writer, and it marks rows it has
 * reconciled with the server by clearing `pending_sync`.
 */

type Row = Record<string, unknown>;

function toCategory(row: Row): FinanceCategory {
  return {
    id: row.id as string,
    name: row.name as string,
    kind: row.kind as TransactionKind,
    icon: (row.icon as string | null) ?? null,
    clientUpdatedAt: row.client_updated_at as string,
    deletedAt: (row.deleted_at as string | null) ?? null,
    pendingSync: Boolean(row.pending_sync),
  };
}

function toTransaction(row: Row): FinanceTransaction {
  return {
    id: row.id as string,
    kind: row.kind as TransactionKind,
    amount: row.amount as number,
    currency: row.currency as string,
    categoryId: (row.category_id as string | null) ?? null,
    occurredAt: row.occurred_at as string,
    note: (row.note as string | null) ?? null,
    clientUpdatedAt: row.client_updated_at as string,
    deletedAt: (row.deleted_at as string | null) ?? null,
    pendingSync: Boolean(row.pending_sync),
  };
}

// --- Categories ------------------------------------------------------------------------------

export async function listCategories(): Promise<FinanceCategory[]> {
  const database = await getFinanceDatabase();
  const rows = await database.getAllAsync<Row>(
    "SELECT * FROM category WHERE deleted_at IS NULL ORDER BY name COLLATE NOCASE ASC"
  );
  return rows.map(toCategory);
}

export async function saveCategory(category: FinanceCategory): Promise<void> {
  const database = await getFinanceDatabase();
  await database.runAsync(
    `INSERT INTO category (id, name, kind, icon, client_updated_at, deleted_at, pending_sync)
     VALUES (?, ?, ?, ?, ?, ?, ?)
     ON CONFLICT(id) DO UPDATE SET
       name = excluded.name,
       kind = excluded.kind,
       icon = excluded.icon,
       client_updated_at = excluded.client_updated_at,
       deleted_at = excluded.deleted_at,
       pending_sync = excluded.pending_sync`,
    [
      category.id,
      category.name,
      category.kind,
      category.icon,
      category.clientUpdatedAt,
      category.deletedAt,
      category.pendingSync ? 1 : 0,
    ]
  );
}

/** Soft delete, mirroring the server — a hard delete could not be replayed to other devices. */
export async function softDeleteCategory(id: string, when: string): Promise<void> {
  const database = await getFinanceDatabase();
  await database.runAsync(
    "UPDATE category SET deleted_at = ?, client_updated_at = ?, pending_sync = 1 WHERE id = ?",
    [when, when, id]
  );
}

// --- Transactions ----------------------------------------------------------------------------

export async function listTransactions(filter: TransactionFilter = {}): Promise<FinanceTransaction[]> {
  const database = await getFinanceDatabase();

  // Built by appending only the clauses actually requested, so an unset filter contributes no
  // SQL at all (rather than a `? IS NULL OR ...` branch the query planner has to work around).
  const clauses: string[] = ["deleted_at IS NULL"];
  const params: (string | number)[] = [];

  if (filter.from) {
    clauses.push("occurred_at >= ?");
    params.push(filter.from);
  }
  if (filter.to) {
    clauses.push("occurred_at <= ?");
    params.push(filter.to);
  }
  if (filter.kind) {
    clauses.push("kind = ?");
    params.push(filter.kind);
  }
  if (filter.categoryId) {
    clauses.push("category_id = ?");
    params.push(filter.categoryId);
  }

  const rows = await database.getAllAsync<Row>(
    `SELECT * FROM money_transaction WHERE ${clauses.join(" AND ")} ORDER BY occurred_at DESC`,
    params
  );
  return rows.map(toTransaction);
}

export async function getTransaction(id: string): Promise<FinanceTransaction | null> {
  const database = await getFinanceDatabase();
  const row = await database.getFirstAsync<Row>("SELECT * FROM money_transaction WHERE id = ?", [id]);
  return row ? toTransaction(row) : null;
}

export async function saveTransaction(transaction: FinanceTransaction): Promise<void> {
  const database = await getFinanceDatabase();
  await database.runAsync(
    `INSERT INTO money_transaction
       (id, kind, amount, currency, category_id, occurred_at, note, client_updated_at, deleted_at, pending_sync)
     VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
     ON CONFLICT(id) DO UPDATE SET
       kind = excluded.kind,
       amount = excluded.amount,
       currency = excluded.currency,
       category_id = excluded.category_id,
       occurred_at = excluded.occurred_at,
       note = excluded.note,
       client_updated_at = excluded.client_updated_at,
       deleted_at = excluded.deleted_at,
       pending_sync = excluded.pending_sync`,
    [
      transaction.id,
      transaction.kind,
      transaction.amount,
      transaction.currency,
      transaction.categoryId,
      transaction.occurredAt,
      transaction.note,
      transaction.clientUpdatedAt,
      transaction.deletedAt,
      transaction.pendingSync ? 1 : 0,
    ]
  );
}

export async function softDeleteTransaction(id: string, when: string): Promise<void> {
  const database = await getFinanceDatabase();
  await database.runAsync(
    "UPDATE money_transaction SET deleted_at = ?, client_updated_at = ?, pending_sync = 1 WHERE id = ?",
    [when, when, id]
  );
}

// --- Sync support ----------------------------------------------------------------------------

/** Rows this device has changed since the last successful sync — the push half of a sync. */
export async function listPendingChanges(): Promise<{
  categories: FinanceCategory[];
  transactions: FinanceTransaction[];
}> {
  const database = await getFinanceDatabase();
  const [categories, transactions] = await Promise.all([
    database.getAllAsync<Row>("SELECT * FROM category WHERE pending_sync = 1"),
    database.getAllAsync<Row>("SELECT * FROM money_transaction WHERE pending_sync = 1"),
  ]);
  return { categories: categories.map(toCategory), transactions: transactions.map(toTransaction) };
}

export async function countPendingChanges(): Promise<number> {
  const database = await getFinanceDatabase();
  const row = await database.getFirstAsync<{ total: number }>(
    `SELECT (SELECT COUNT(*) FROM category WHERE pending_sync = 1)
          + (SELECT COUNT(*) FROM money_transaction WHERE pending_sync = 1) AS total`
  );
  return row?.total ?? 0;
}

export async function getLastSyncedAt(): Promise<string | null> {
  const database = await getFinanceDatabase();
  const row = await database.getFirstAsync<{ last_synced_at: string | null }>(
    "SELECT last_synced_at FROM sync_state WHERE id = 1"
  );
  return row?.last_synced_at ?? null;
}

/**
 * Applies a completed sync round-trip atomically: server rows are written, the rows this device
 * pushed are cleared of `pending_sync`, and the new watermark is stored — all in one SQLite
 * transaction. Splitting these would risk advancing the watermark while some rows failed to
 * write, which would silently drop those changes forever.
 *
 * Uses `withExclusiveTransactionAsync`, not the plain `withTransactionAsync` — expo-sqlite's own
 * docs say the plain version "is not exclusive and can be interrupted by other async queries",
 * i.e. a save/delete the user makes while a sync is in flight could interleave inside this
 * transaction and get silently rolled back with it, exactly the data-loss scenario the comment
 * above says this transaction exists to prevent. The exclusive variant instead makes a
 * concurrent write fail fast with "database is locked" — see callers, which already retry on the
 * next sync pass rather than surfacing that as a fatal error.
 */
export async function applySyncResult(params: {
  categories: FinanceCategory[];
  transactions: FinanceTransaction[];
  pushedCategoryIds: string[];
  pushedTransactionIds: string[];
  syncedAt: string;
}): Promise<void> {
  const database = await getFinanceDatabase();

  await database.withExclusiveTransactionAsync(async (txn) => {
    for (const category of params.categories) {
      await upsertCategoryInTransaction(txn, category);
    }
    for (const transaction of params.transactions) {
      await upsertTransactionInTransaction(txn, transaction);
    }

    // Clear the flag only on rows whose push the server accepted in THIS round-trip. Anything
    // edited while the request was in flight keeps its flag and goes out on the next sync.
    await clearPendingFlags(txn, "category", params.pushedCategoryIds);
    await clearPendingFlags(txn, "money_transaction", params.pushedTransactionIds);

    await txn.runAsync("UPDATE sync_state SET last_synced_at = ? WHERE id = 1", [params.syncedAt]);
  });
}

async function upsertCategoryInTransaction(database: SQLite.SQLiteDatabase, category: FinanceCategory) {
  await database.runAsync(
    `INSERT INTO category (id, name, kind, icon, client_updated_at, deleted_at, pending_sync)
     VALUES (?, ?, ?, ?, ?, ?, 0)
     ON CONFLICT(id) DO UPDATE SET
       name = excluded.name, kind = excluded.kind, icon = excluded.icon,
       client_updated_at = excluded.client_updated_at, deleted_at = excluded.deleted_at,
       pending_sync = 0
     -- Never overwrite a row the user has edited again since this response was generated.
     WHERE category.pending_sync = 0`,
    [category.id, category.name, category.kind, category.icon, category.clientUpdatedAt, category.deletedAt]
  );
}

async function upsertTransactionInTransaction(database: SQLite.SQLiteDatabase, transaction: FinanceTransaction) {
  await database.runAsync(
    `INSERT INTO money_transaction
       (id, kind, amount, currency, category_id, occurred_at, note, client_updated_at, deleted_at, pending_sync)
     VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, 0)
     ON CONFLICT(id) DO UPDATE SET
       kind = excluded.kind, amount = excluded.amount, currency = excluded.currency,
       category_id = excluded.category_id, occurred_at = excluded.occurred_at, note = excluded.note,
       client_updated_at = excluded.client_updated_at, deleted_at = excluded.deleted_at,
       pending_sync = 0
     WHERE money_transaction.pending_sync = 0`,
    [
      transaction.id,
      transaction.kind,
      transaction.amount,
      transaction.currency,
      transaction.categoryId,
      transaction.occurredAt,
      transaction.note,
      transaction.clientUpdatedAt,
      transaction.deletedAt,
    ]
  );
}

async function clearPendingFlags(database: SQLite.SQLiteDatabase, table: string, ids: string[]) {
  if (ids.length === 0) {
    return;
  }
  // Chunked because SQLite caps the number of bound parameters per statement (999 by default).
  const CHUNK_SIZE = 500;
  for (let start = 0; start < ids.length; start += CHUNK_SIZE) {
    const chunk = ids.slice(start, start + CHUNK_SIZE);
    const placeholders = chunk.map(() => "?").join(", ");
    await database.runAsync(
      `UPDATE ${table} SET pending_sync = 0 WHERE id IN (${placeholders})`,
      chunk
    );
  }
}
