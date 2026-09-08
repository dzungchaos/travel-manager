import { InputNumber } from "antd";

/**
 * Thousand-separated numeric input for money amounts (VND-style grouping, 2 decimal places,
 * min 0). Thin wrapper around antd's `InputNumber` used anywhere an amount is entered:
 * `ExpenseForm` (amount + each custom split), `TransactionFormModal` (personal-finance amount).
 * @param {object} props
 * @param {number|undefined} props.value - controlled value, typically wired through antd `Form.Item`.
 * @param {(value: number|null) => void} props.onChange
 * @param {object} [props.style] - merged over the default `{ width: "100%" }`.
 * @param {object} [props.rest] - forwarded to antd's `InputNumber` (e.g. `placeholder`, `disabled`).
 */
export default function CurrencyInput({ value, onChange, style, ...rest }) {
  return (
    <InputNumber
      value={value}
      onChange={onChange}
      min={0}
      precision={2}
      style={{ width: "100%", ...style }}
      formatter={(val) => `${val}`.replace(/\B(?=(\d{3})+(?!\d))/g, ",")}
      parser={(val) => val.replace(/,/g, "")}
      {...rest}
    />
  );
}
