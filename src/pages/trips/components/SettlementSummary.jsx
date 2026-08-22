import { Empty, List, Tag, Typography } from "antd";
import { ArrowRightOutlined } from "@ant-design/icons";
import { formatCurrency } from "../../../utils/currencyFormatter";

export default function SettlementSummary({ settlement }) {
  if (!settlement || settlement.transactions.length === 0) {
    return <Empty description="Không có công nợ cần thanh toán" />;
  }

  return (
    <>
      <Typography.Paragraph type="secondary">
        Tất cả số tiền đã được quy đổi về <Tag>{settlement.currency}</Tag>
      </Typography.Paragraph>
      <List
        dataSource={settlement.transactions}
        renderItem={(tx) => (
          <List.Item>
            <Typography.Text strong>{tx.fromDisplayName}</Typography.Text>
            <ArrowRightOutlined style={{ margin: "0 12px" }} />
            <Typography.Text strong>{tx.toDisplayName}</Typography.Text>
            <span style={{ marginLeft: "auto", fontWeight: 600 }}>
              {formatCurrency(tx.amount, settlement.currency)}
            </span>
          </List.Item>
        )}
      />
    </>
  );
}
