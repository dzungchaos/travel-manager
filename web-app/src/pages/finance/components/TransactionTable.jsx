import { Empty, Popconfirm, Table, Typography } from "antd";
import { formatCurrency } from "../../../utils/currencyFormatter";
import { formatDateTime } from "../../../utils/dateFormatter";

/**
 * Paginated table of personal-finance transactions — `FinancePage`'s "Giao dịch" tab main
 * content, below `TransactionFilterBar`. Each row shows time/category/note/signed amount
 * (green "+" for income, red "−" for expense) and "Sửa"/"Xoá" actions. Purely presentational —
 * no data fetching of its own (the parent's `useFinanceTransactions` hook owns the data).
 * @param {object} props
 * @param {Array<object>} props.transactions - `{id, kind, amount, currency, categoryId, occurredAt, note}` each.
 * @param {Array<{id, name}>} props.categories - used to resolve `categoryId` to a name.
 * @param {boolean} props.loading
 * @param {(transaction: object) => void} props.onEdit - called with the row when "Sửa" is clicked.
 * @param {(id: string|number) => void} props.onDelete - called with the id after the "Xoá" confirm.
 */
export default function TransactionTable({ transactions, categories, loading, onEdit, onDelete }) {
  const categoryById = new Map(categories.map((c) => [c.id, c]));

  const columns = [
    {
      title: "Thời điểm",
      dataIndex: "occurredAt",
      render: (value) => formatDateTime(value),
      width: 170,
    },
    {
      title: "Danh mục",
      dataIndex: "categoryId",
      render: (categoryId) => categoryById.get(categoryId)?.name ?? "Chưa phân loại",
    },
    {
      title: "Ghi chú",
      dataIndex: "note",
      render: (note) => note || <Typography.Text type="secondary">—</Typography.Text>,
    },
    {
      title: "Số tiền",
      dataIndex: "amount",
      align: "right",
      render: (amount, record) => (
        <Typography.Text type={record.kind === "INCOME" ? "success" : "danger"} strong>
          {record.kind === "INCOME" ? "+" : "−"}
          {formatCurrency(amount, record.currency)}
        </Typography.Text>
      ),
    },
    {
      title: "",
      key: "actions",
      width: 130,
      render: (_, record) => (
        <span style={{ display: "flex", gap: 8 }}>
          <a onClick={() => onEdit(record)}>Sửa</a>
          <Popconfirm title="Xoá giao dịch này?" onConfirm={() => onDelete(record.id)} okText="Xoá" cancelText="Huỷ">
            <a>Xoá</a>
          </Popconfirm>
        </span>
      ),
    },
  ];

  return (
    <Table
      rowKey="id"
      columns={columns}
      dataSource={transactions}
      loading={loading}
      pagination={{ pageSize: 20 }}
      locale={{ emptyText: <Empty description="Chưa có giao dịch nào trong khoảng thời gian này" /> }}
    />
  );
}
