import { Select } from "antd";

const KIND_OPTIONS = [
  { value: "EXPENSE", label: "Chi" },
  { value: "INCOME", label: "Thu" },
];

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
