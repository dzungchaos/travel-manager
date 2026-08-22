import { InputNumber } from "antd";

// Thousand-separated numeric input for money amounts (VND-style grouping, 2 decimal places).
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
