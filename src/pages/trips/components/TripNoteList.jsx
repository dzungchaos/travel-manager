import { Button, Empty, List, Typography } from "antd";
import { formatDateTime } from "../../../utils/dateFormatter";

const URL_PATTERN = /^https?:\/\/\S+$/;

function renderContent(content) {
  return content.split(/(\s+)/).map((token, index) =>
    URL_PATTERN.test(token) ? (
      <Typography.Link key={index} href={token} target="_blank" rel="noopener noreferrer">
        {token}
      </Typography.Link>
    ) : (
      token
    )
  );
}

export default function TripNoteList({ notes, members, onDelete }) {
  if (notes.length === 0) {
    return <Empty description="Chưa có ghi chú nào" />;
  }

  function displayNameOf(userId) {
    return members.find((m) => m.userId === userId)?.displayName ?? `#${userId}`;
  }

  return (
    <List
      itemLayout="horizontal"
      dataSource={notes}
      renderItem={(note) => (
        <List.Item
          actions={[
            <Button key="delete" danger type="link" onClick={() => onDelete(note.id)}>
              Xóa
            </Button>,
          ]}
        >
          <List.Item.Meta
            title={<Typography.Paragraph style={{ marginBottom: 0 }}>{renderContent(note.content)}</Typography.Paragraph>}
            description={`${displayNameOf(note.createdBy)} · ${formatDateTime(note.createdAt)}`}
          />
        </List.Item>
      )}
    />
  );
}
