import { Select } from "antd";

const KIND_OPTIONS = [
  { value: "EXPENSE", label: "Chi" },
  { value: "INCOME", label: "Thu" },
];

/**
 * Filter bar for `FinancePage`'s "Giao dịch" tab — kind (Thu/Chi/all) + category, category
 * options narrowed to the selected kind. Controlled component: state lives in `FinancePage`,
 * fed through to `useFinanceTransactions`.
 * @param {object} props
 * @param {"INCOME"|"EXPENSE"|undefined} props.kind
 * @param {(value: string|undefined) => void} props.onKindChange - also clears the category
 *   filter (a category selected under one kind is meaningless once kind changes).
 * @param {string|number|undefined} props.categoryId
 * @param {(value: string|number|undefined) => void} props.onCategoryChange
 * @param {Array<{id, name, kind}>} props.categories - full list; filtered here to `kind`.
 */
export default function TransactionFilterBar({ kind, onKindChange, categoryId, onCategoryChange, categories }) {
  const categoryOptions = categories
    .filter((c) => !kind || c.kind === kind)
    .map((c) => ({ value: c.id, label: c.name }));

  return (
    <div style={{ display: "flex", gap: 12, marginBottom: 16, flexWrap: "wrap" }}>
      <Select
        allowClear
        placeholder="Tất cả (thu + chi)"
        value={kind}
        onChange={(value) => {
          onKindChange(value);
          // A category selected under one kind is meaningless once the kind filter changes.
          onCategoryChange(undefined);
        }}
        options={KIND_OPTIONS}
        style={{ minWidth: 160 }}
      />
      <Select
        allowClear
        placeholder="Lọc theo danh mục"
        value={categoryId}
        onChange={onCategoryChange}
        options={categoryOptions}
        style={{ minWidth: 200 }}
      />
    </div>
  );
}
