import type {
  CategoryBreakdown,
  CurrencyTotal,
  FinanceCategory,
  FinanceSummary,
  FinanceTransaction,
} from "./types";

const UNCATEGORISED_LABEL = "Chưa phân loại";

/**
 * Computes the statistics screen's figures from rows already in local storage.
 *
 * The server has an equivalent endpoint, but the app deliberately does not call it: doing the
 * arithmetic locally means the charts work offline and always agree with the list on the previous
 * screen, which would not be true if one came from SQLite and the other from the network.
 *
 * A pure function of its inputs — no storage, no React — so it is trivially testable and could be
 * reused as-is by a web client.
 */
export function summarise(
  transactions: FinanceTransaction[],
  categories: FinanceCategory[]
): FinanceSummary {
  const visible = transactions.filter((t) => !t.deletedAt);
  const categoryById = new Map(categories.map((c) => [c.id, c]));

  return {
    totals: totalsPerCurrency(visible),
    byCategory: breakdown(visible, categoryById),
  };
}

function totalsPerCurrency(transactions: FinanceTransaction[]): CurrencyTotal[] {
  // Currencies are never converted into one another — this app has no exchange-rate source, and
  // summing 100 USD into a VND total would produce a confidently wrong number.
  const byCurrency = new Map<string, CurrencyTotal>();

  for (const transaction of transactions) {
    const current = byCurrency.get(transaction.currency) ?? {
      currency: transaction.currency,
      income: 0,
      expense: 0,
      net: 0,
    };
    if (transaction.kind === "INCOME") {
      current.income += transaction.amount;
    } else {
      current.expense += transaction.amount;
    }
    current.net = current.income - current.expense;
    byCurrency.set(transaction.currency, current);
  }

  return [...byCurrency.values()];
}

function breakdown(
  transactions: FinanceTransaction[],
  categoryById: Map<string, FinanceCategory>
): CategoryBreakdown[] {
  const buckets = new Map<string, CategoryBreakdown>();
  // Denominator per kind+currency, so the slices of any one chart always add up to 100%.
  const kindCurrencyTotals = new Map<string, number>();

  for (const transaction of transactions) {
    const key = `${transaction.kind}|${transaction.currency}|${transaction.categoryId ?? ""}`;
    const category = transaction.categoryId ? categoryById.get(transaction.categoryId) : undefined;

    const bucket = buckets.get(key) ?? {
      categoryId: transaction.categoryId,
      categoryName: category?.name ?? UNCATEGORISED_LABEL,
      icon: category?.icon ?? null,
      kind: transaction.kind,
      currency: transaction.currency,
      total: 0,
      percentage: 0,
    };
    bucket.total += transaction.amount;
    buckets.set(key, bucket);

    const totalKey = `${transaction.kind}|${transaction.currency}`;
    kindCurrencyTotals.set(totalKey, (kindCurrencyTotals.get(totalKey) ?? 0) + transaction.amount);
  }

  return [...buckets.values()]
    .map((bucket) => {
      const denominator = kindCurrencyTotals.get(`${bucket.kind}|${bucket.currency}`) ?? 0;
      return {
        ...bucket,
        percentage: denominator === 0 ? 0 : Math.round((bucket.total / denominator) * 1000) / 10,
      };
    })
    .sort((a, b) => b.total - a.total);
}
