import { Empty, List, Space, Tag } from "antd";
import { formatCurrency } from "../../../utils/currencyFormatter";
import { formatDateTime } from "../../../utils/dateFormatter";
import { categoryLabel } from "../../../utils/expenseCategories";

function memberName(members, userId) {
  return members.find((m) => m.userId === userId)?.displayName ?? `#${userId}`;
}

function placeName(places, placeId) {
  return places.find((p) => p.id === placeId)?.name;
}

export default function ExpenseList({ expenses, members, places }) {
  if (expenses.length === 0) {
    return <Empty description="Chưa có khoản chi nào" />;
  }

  return (
    <List
      itemLayout="horizontal"
      dataSource={expenses}
      renderItem={(expense) => (
        <List.Item>
          <List.Item.Meta
            title={
              <Space>
                {expense.title}
                <Tag>{categoryLabel(expense.category)}</Tag>
              </Space>
            }
            description={
              <>
                <div>
                  {formatCurrency(expense.amount, expense.currency)} · {memberName(members, expense.paidBy)} đã trả ·{" "}
                  {formatDateTime(expense.spentAt)}
                </div>
                {expense.placeId && <div>Địa điểm: {placeName(places, expense.placeId) ?? `#${expense.placeId}`}</div>}
                <div style={{ color: "#999" }}>
                  Chia:{" "}
                  {expense.splits
                    .map((s) => `${memberName(members, s.userId)} (${formatCurrency(s.amount, expense.currency)})`)
                    .join(", ")}
                </div>
              </>
            }
          />
        </List.Item>
      )}
    />
  );
}
