/**
 * Formats a numeric amount with its currency code (e.g. "1,234.50 VND"), Vietnamese locale
 * grouping. Used everywhere a money value is displayed: `ExpenseList`, `SettlementSummary`,
 * `TransactionTable`, `CategoryBreakdownChart`, the finance totals row, etc.
 * @param {number|null|undefined} amount
 * @param {string|undefined} currency - ISO-ish currency code (e.g. "VND", "USD"); defaults to "VND".
 * @returns {string} `""` for `null`/`undefined` amount; falls back to a plain grouped number +
 *   raw code if `currency` isn't a code `Intl.NumberFormat` recognizes.
 */
export function formatCurrency(amount, currency) {
  if (amount === null || amount === undefined) return "";
  try {
    return new Intl.NumberFormat("vi-VN", {
      style: "currency",
      currency: currency || "VND",
      currencyDisplay: "code",
      maximumFractionDigits: 2,
    }).format(amount);
  } catch {
    // Unknown/invalid currency code — fall back to a plain number + the raw code.
    return `${new Intl.NumberFormat("vi-VN").format(amount)} ${currency ?? ""}`.trim();
  }
}
