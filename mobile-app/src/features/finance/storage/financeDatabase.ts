import * as SQLite from "expo-sqlite";

const DATABASE_NAME = "finance.db";

/**
 * Owns the SQLite connection and schema for the finance feature.
 *
 * Offline-first means the local database is the source of truth the UI reads from: every screen
 * queries SQLite and never waits on the network, and sync reconciles in the background. So the
 * local schema mirrors the server's, plus one extra column — `pending_sync` — marking rows this
 * device has changed but not yet handed over.
 *
 * The connection is opened once and reused. Opening per-query would leak native handles on a
 * long-lived app and serialise every read behind a fresh open.
 */
let databasePromise: Promise<SQLite.SQLiteDatabase> | null = null;

const SCHEMA = `
PRAGMA journal_mode = WAL;

CREATE TABLE IF NOT EXISTS category (
  id                TEXT PRIMARY KEY NOT NULL,
  name              TEXT NOT NULL,
  kind              TEXT NOT NULL,
  icon              TEXT,
  client_updated_at TEXT NOT NULL,
  deleted_at        TEXT,
  pending_sync      INTEGER NOT NULL DEFAULT 0
);

CREATE TABLE IF NOT EXISTS money_transaction (
  id                TEXT PRIMARY KEY NOT NULL,
  kind              TEXT NOT NULL,
  amount            REAL NOT NULL,
  currency          TEXT NOT NULL,
  category_id       TEXT,
  occurred_at       TEXT NOT NULL,
  note              TEXT,
  client_updated_at TEXT NOT NULL,
  deleted_at        TEXT,
  pending_sync      INTEGER NOT NULL DEFAULT 0
);

CREATE INDEX IF NOT EXISTS idx_transaction_occurred ON money_transaction (occurred_at);
CREATE INDEX IF NOT EXISTS idx_transaction_pending ON money_transaction (pending_sync);
CREATE INDEX IF NOT EXISTS idx_category_pending ON category (pending_sync);

-- Single-row table holding the sync watermark returned by the server. Stored here rather than in
-- AsyncStorage so it can never drift out of step with the rows it describes: both are written in
-- the same SQLite transaction.
CREATE TABLE IF NOT EXISTS sync_state (
  id             INTEGER PRIMARY KEY CHECK (id = 1),
  last_synced_at TEXT
);
INSERT OR IGNORE INTO sync_state (id, last_synced_at) VALUES (1, NULL);
`;

export function getFinanceDatabase(): Promise<SQLite.SQLiteDatabase> {
  if (!databasePromise) {
    databasePromise = SQLite.openDatabaseAsync(DATABASE_NAME).then(async (database) => {
      await database.execAsync(SCHEMA);
      return database;
    });
  }
  return databasePromise;
}

/**
 * Closes the connection and forgets it. Only needed when the signed-in user changes — the local
 * database holds one account's data, so leaving it open across a logout would show the next user
 * the previous one's transactions.
 */
export async function closeFinanceDatabase(): Promise<void> {
  if (!databasePromise) {
    return;
  }
  const database = await databasePromise;
  databasePromise = null;
  await database.closeAsync();
}

/** Wipes local data (used on logout). Kept next to the schema so the two stay in step. */
export async function clearFinanceDatabase(): Promise<void> {
  const database = await getFinanceDatabase();
  await database.execAsync(`
    DELETE FROM category;
    DELETE FROM money_transaction;
    UPDATE sync_state SET last_synced_at = NULL WHERE id = 1;
  `);
}
