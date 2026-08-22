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
