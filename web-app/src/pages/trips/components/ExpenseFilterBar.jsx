import { Select } from "antd";
import DateRangePicker from "../../../components/common/DateRangePicker";
import { EXPENSE_CATEGORIES } from "../../../utils/expenseCategories";

/**
 * Filter bar for the "Chi tiêu" tab's `ExpenseList` — category dropdown + date-time range.
 * Controlled component: all state lives in `TripDetailPage`, which feeds the values through to
 * `useExpenses`.
 * @param {object} props
 * @param {string|undefined} props.category - selected `EXPENSE_CATEGORIES` value, or `undefined` for "all".
 * @param {(value: string|undefined) => void} props.onCategoryChange
 * @param {[string|undefined, string|undefined]} props.dateRange - `[fromDate, toDate]` ISO date-times.
 * @param {(value: [string|undefined, string|undefined]) => void} props.onDateRangeChange
 */
export default function ExpenseFilterBar({ category, onCategoryChange, dateRange, onDateRangeChange }) {
  return (
    <div style={{ display: "flex", gap: 12, marginBottom: 16, flexWrap: "wrap" }}>
      <Select
        allowClear
        placeholder="Lọc theo phân loại"
        value={category}
        onChange={onCategoryChange}
        options={EXPENSE_CATEGORIES}
        style={{ minWidth: 200 }}
      />
      <DateRangePicker value={dateRange} onChange={onDateRangeChange} showTime style={{ minWidth: 280 }} />
    </div>
  );
}
