import DateRangePicker from "../../../components/common/DateRangePicker";

/**
 * Filter bar for the "Địa điểm" tab's `PlaceList` — a single date-time range filtering on each
 * place's `createdAt`. Controlled component: state lives in `TripDetailPage`.
 * @param {object} props
 * @param {[string|undefined, string|undefined]} props.dateRange
 * @param {(value: [string|undefined, string|undefined]) => void} props.onDateRangeChange
 */
export default function PlaceFilterBar({ dateRange, onDateRangeChange }) {
  return (
    <div style={{ marginBottom: 16 }}>
      <DateRangePicker value={dateRange} onChange={onDateRangeChange} showTime style={{ maxWidth: 320 }} />
    </div>
  );
}
