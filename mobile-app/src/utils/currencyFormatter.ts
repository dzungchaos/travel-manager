/**
 * Formats a raw number as `"1.234.567 VND"`-style text (`currencyDisplay: "code"`, so it shows the
 * ISO code rather than a locale symbol — appropriate since this app deals with many currencies per
 * trip, not just VND). Returns `""` for `null`/`undefined` so call sites can pass state directly
 * (e.g. an unset amount) without a guard. Falls back to a plain number + code string if
 * `Intl.NumberFormat` rejects the currency (defensive — every currency used in this app is a
 * standard ISO code from the fixed `CURRENCIES` lists, so this branch is not expected to trigger).
 */
export function formatCurrency(amount: number | null | undefined, currency?: string): string {
  if (amount === null || amount === undefined) return "";
  try {
    return new Intl.NumberFormat("vi-VN", {
      style: "currency",
      currency: currency || "VND",
      currencyDisplay: "code",
      maximumFractionDigits: 2,
    }).format(amount);
  } catch {
    return `${new Intl.NumberFormat("vi-VN").format(amount)} ${currency ?? ""}`.trim();
  }
}
