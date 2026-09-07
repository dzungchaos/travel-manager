import { Empty, Popconfirm, Table, Typography } from "antd";
import { formatCurrency } from "../../../utils/currencyFormatter";
import { formatDateTime } from "../../../utils/dateFormatter";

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
