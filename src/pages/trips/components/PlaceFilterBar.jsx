import DateRangePicker from "../../../components/common/DateRangePicker";

export default function PlaceFilterBar({ dateRange, onDateRangeChange }) {
  return (
    <div style={{ marginBottom: 16 }}>
      <DateRangePicker value={dateRange} onChange={onDateRangeChange} showTime style={{ maxWidth: 320 }} />
    </div>
  );
}
