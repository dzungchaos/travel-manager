import { summarise } from "../../../src/features/finance/financeSummary";
import type { FinanceCategory, FinanceTransaction } from "../../../src/features/finance/types";

function transaction(overrides: Partial<FinanceTransaction>): FinanceTransaction {
  return {
    id: Math.random().toString(36).slice(2),
    kind: "EXPENSE",
    amount: 0,
    currency: "VND",
    categoryId: null,
    occurredAt: new Date().toISOString(),
    note: null,
    clientUpdatedAt: new Date().toISOString(),
    deletedAt: null,
    pendingSync: false,
    ...overrides,
  };
}

function category(id: string, name: string, kind: FinanceCategory["kind"]): FinanceCategory {
  return {
    id,
    name,
    kind,
    icon: null,
    clientUpdatedAt: new Date().toISOString(),
    deletedAt: null,
    pendingSync: false,
  };
}

describe("summarise", () => {
  it("tính thu, chi và số dư cho từng loại tiền tệ", () => {
    const summary = summarise(
      [
        transaction({ kind: "INCOME", amount: 20_000_000 }),
        transaction({ kind: "EXPENSE", amount: 5_000_000 }),
        transaction({ kind: "EXPENSE", amount: 120, currency: "USD" }),
      ],
      []
    );

    const vnd = summary.totals.find((t) => t.currency === "VND");
    expect(vnd).toEqual({ currency: "VND", income: 20_000_000, expense: 5_000_000, net: 15_000_000 });

    // Currencies must never be merged — the app has no exchange rates.
    const usd = summary.totals.find((t) => t.currency === "USD");
    expect(usd).toEqual({ currency: "USD", income: 0, expense: 120, net: -120 });
  });

  it("tính phần trăm theo từng loại giao dịch + tiền tệ", () => {
    const summary = summarise(
      [
        transaction({ kind: "EXPENSE", amount: 750_000, categoryId: "food" }),
        transaction({ kind: "EXPENSE", amount: 250_000, categoryId: "bus" }),
        // Income must not dilute the expense percentages.
        transaction({ kind: "INCOME", amount: 9_000_000, categoryId: "salary" }),
      ],
      [
        category("food", "Ăn uống", "EXPENSE"),
        category("bus", "Đi lại", "EXPENSE"),
        category("salary", "Lương", "INCOME"),
      ]
    );

    expect(summary.byCategory.find((b) => b.categoryId === "food")?.percentage).toBe(75);
    expect(summary.byCategory.find((b) => b.categoryId === "bus")?.percentage).toBe(25);
    expect(summary.byCategory.find((b) => b.categoryId === "salary")?.percentage).toBe(100);
  });

  it("gộp giao dịch chưa phân loại thành một mục", () => {
    const summary = summarise(
      [
        transaction({ kind: "EXPENSE", amount: 100_000 }),
        transaction({ kind: "EXPENSE", amount: 50_000 }),
      ],
      []
    );

    expect(summary.byCategory).toHaveLength(1);
    expect(summary.byCategory[0]).toMatchObject({
      categoryId: null,
      categoryName: "Chưa phân loại",
      total: 150_000,
    });
  });

  it("bỏ qua giao dịch đã xoá mềm", () => {
    const summary = summarise(
      [
        transaction({ kind: "EXPENSE", amount: 100_000 }),
        transaction({ kind: "EXPENSE", amount: 999_000, deletedAt: new Date().toISOString() }),
      ],
      []
    );

    expect(summary.totals[0].expense).toBe(100_000);
  });

  it("không chia cho 0 khi chưa có giao dịch", () => {
    const summary = summarise([], []);
    expect(summary.totals).toEqual([]);
    expect(summary.byCategory).toEqual([]);
  });
});
