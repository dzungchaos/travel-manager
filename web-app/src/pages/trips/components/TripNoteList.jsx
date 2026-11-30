import { Button, Empty, List, Typography } from "antd";
import { formatDateTime } from "../../../utils/dateFormatter";

const URL_PATTERN = /^https?:\/\/\S+$/;

/**
 * Splits note content on whitespace and turns any whole-token URL into a clickable link (e.g. a
 * pasted Google Photos link), leaving surrounding text as plain text.
 * @param {string} content
 * @returns {Array<string|import("react").ReactNode>}
 */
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

/**
 * Read-only list of a trip's free-text notes — the "Ghi chú" tab's main content in
 * `TripDetailPage`, below `TripNoteForm`. Any member can delete any note, not just their own
 * (no per-note ownership model, docs/CLAUDE.md §13).
 * @param {object} props
 * @param {Array<{id, content, createdBy, createdAt}>} props.notes
 * @param {Array<{userId, displayName}>} props.members - used to resolve `createdBy` to a display name.
 * @param {(noteId: string|number) => void} props.onDelete - called with the note id when "Xóa" is clicked.
 */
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
