import { Select } from "antd";
import DateRangePicker from "../../../components/common/DateRangePicker";
import { EXPENSE_CATEGORIES } from "../../../utils/expenseCategories";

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
