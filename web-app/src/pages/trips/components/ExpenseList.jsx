import { Empty, List, Space, Tag } from "antd";
import { formatCurrency } from "../../../utils/currencyFormatter";
import { formatDateTime } from "../../../utils/dateFormatter";
import { categoryLabel } from "../../../utils/expenseCategories";

/** Resolves a member's display name by id, falling back to `#<id>` if not found in `members`. */
function memberName(members, userId) {
  return members.find((m) => m.userId === userId)?.displayName ?? `#${userId}`;
}

/** Resolves a place's name by id. */
function placeName(places, placeId) {
  return places.find((p) => p.id === placeId)?.name;
}

/**
 * Read-only list of a trip's expenses — the "Chi tiêu" tab's main content in `TripDetailPage`,
 * below `ExpenseForm` and `ExpenseFilterBar`. Each row shows the amount, category tag, who paid,
 * when, the linked place (if any), and the per-person split breakdown. Purely presentational —
 * no data fetching or mutation of its own (the parent's `useExpenses` hook owns the data).
 * @param {object} props
 * @param {Array<object>} props.expenses - each with `title`, `amount`, `currency`, `category`,
 *   `paidBy`, `spentAt`, `placeId?`, `splits: Array<{userId, amount}>`.
 * @param {Array<object>} props.members - trip members, used to resolve `paidBy`/split `userId`s to names.
 * @param {Array<object>} props.places - trip places, used to resolve `placeId` to a name.
 */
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
                <div>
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
