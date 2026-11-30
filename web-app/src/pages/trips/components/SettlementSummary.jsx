import { useState } from "react";
import { Button, Empty, List, Tag, Typography, message } from "antd";
import { ArrowRightOutlined } from "@ant-design/icons";
import { formatCurrency } from "../../../utils/currencyFormatter";
import { confirmSettlementPayment } from "../../../api/tripApi";
import { useAuth } from "../../../hooks/useAuth";
import { extractErrorMessage } from "../../../utils/errorMessage";

/**
 * "Công nợ" tab content in `TripDetailPage` — lists the debt-simplified transactions (who owes
 * whom, in the trip's settlement currency) and lets the current user, when they're the creditor
 * (`tx.toUserId === user.id`), confirm a payment as received (feature added 2026-09-08). Shows a
 * "Xác nhận đã nhận tất cả" shortcut when more than one debt is owed to the current user.
 *
 * Side effect: on confirm, calls `tripApi.confirmSettlementPayment` and passes the recomputed
 * settlement up via `onUpdated` — the parent owns the settlement state, this component only
 * renders it and triggers the mutation.
 * @param {object} props
 * @param {string|number} props.tripId
 * @param {{currency: string, transactions: Array<{fromUserId, fromDisplayName, toUserId,
 *   toDisplayName, amount}>}|null} props.settlement
 * @param {(settlement: object) => void} props.onUpdated - called with the server's recomputed
 *   settlement after a successful confirm.
 */
export default function SettlementSummary({ tripId, settlement, onUpdated }) {
  const { user } = useAuth();
  const [confirmingKey, setConfirmingKey] = useState(null);

  if (!settlement || settlement.transactions.length === 0) {
    return <Empty description="Không có công nợ cần thanh toán" />;
  }

  const owedToMe = settlement.transactions.filter((tx) => tx.toUserId === user?.id);

  async function handleConfirm(key, fromUserId) {
    setConfirmingKey(key);
    try {
      onUpdated(await confirmSettlementPayment(tripId, fromUserId));
    } catch (e) {
      message.error(extractErrorMessage(e, "Không thể xác nhận đã nhận tiền"));
    } finally {
      setConfirmingKey(null);
    }
  }

  return (
    <>
      <Typography.Paragraph type="secondary">
        Tất cả số tiền đã được quy đổi về <Tag>{settlement.currency}</Tag>
      </Typography.Paragraph>
      {owedToMe.length > 1 ? (
        <Button
          type="primary"
          ghost
          style={{ marginBottom: 12 }}
          loading={confirmingKey === "all"}
          disabled={confirmingKey !== null}
          onClick={() => handleConfirm("all")}
        >
          Xác nhận đã nhận tất cả
        </Button>
      ) : null}
      <List
        dataSource={settlement.transactions}
        renderItem={(tx) => {
          const key = String(tx.fromUserId);
          return (
            <List.Item>
              <Typography.Text strong>{tx.fromDisplayName}</Typography.Text>
              <ArrowRightOutlined style={{ margin: "0 12px" }} />
              <Typography.Text strong>{tx.toDisplayName}</Typography.Text>
              <span style={{ marginLeft: "auto", fontWeight: 600 }}>
                {formatCurrency(tx.amount, settlement.currency)}
              </span>
              {tx.toUserId === user?.id ? (
                <Button
                  type="link"
                  size="small"
                  loading={confirmingKey === key}
                  disabled={confirmingKey !== null}
                  onClick={() => handleConfirm(key, tx.fromUserId)}
                >
                  Đã nhận
                </Button>
              ) : null}
            </List.Item>
          );
        }}
      />
    </>
  );
}
