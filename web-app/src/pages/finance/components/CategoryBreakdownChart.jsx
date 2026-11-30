import { Typography, theme } from "antd";
import { formatCurrency } from "../../../utils/currencyFormatter";

/**
 * Ranked proportional-bar chart for the "Thống kê" tab of `FinancePage` — same visual choice as
 * mobile-app's `CategoryBreakdownChart`: readable with a dozen categories (unlike a pie chart,
 * which turns into unlabelled slivers), ranks largest-first (the question people actually ask
 * of their spending), and needs no charting library — plain styled `div`s do the whole job.
 * Purely presentational; the parent pre-filters `slices` to one kind (Thu or Chi) before passing them in.
 * @param {object} props
 * @param {Array<{kind: "INCOME"|"EXPENSE", currency: string, categoryId: string|number|null,
 *   categoryName: string, total: number, percentage: number}>} props.slices - one entry per
 *   (kind, currency, category) group from `financeApi.getSummary`'s `byCategory`.
 */
export default function CategoryBreakdownChart({ slices }) {
  const { token } = theme.useToken();
  const largest = Math.max(...slices.map((slice) => slice.total), 0);

  return (
    <div>
      {slices.map((slice) => {
        const width = largest === 0 ? 0 : Math.max((slice.total / largest) * 100, 2);
        const barColor = slice.kind === "INCOME" ? token.colorSuccess : token.colorPrimary;

        return (
          <div key={`${slice.kind}-${slice.currency}-${slice.categoryId ?? "none"}`} style={{ marginBottom: 16 }}>
            <div style={{ display: "flex", justifyContent: "space-between", marginBottom: 6 }}>
              <Typography.Text>{slice.categoryName}</Typography.Text>
              <Typography.Text>{formatCurrency(slice.total, slice.currency)}</Typography.Text>
            </div>
            <div style={{ height: 10, borderRadius: 5, background: token.colorFillSecondary, overflow: "hidden" }}>
              <div style={{ width: `${width}%`, height: "100%", borderRadius: 5, background: barColor }} />
            </div>
            <Typography.Text type="secondary" style={{ fontSize: 12 }}>
              {slice.percentage}%
            </Typography.Text>
          </div>
        );
      })}
    </div>
  );
}
