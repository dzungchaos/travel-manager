import { useState } from "react";
import { Avatar, Button, Empty, Input, List, Typography, message } from "antd";
import { UserOutlined } from "@ant-design/icons";
import * as friendApi from "../../../api/friendApi";
import * as tripApi from "../../../api/tripApi";
import { extractErrorMessage } from "../../../utils/errorMessage";

/**
 * "Thành viên" tab content in `TripDetailPage` — searches the current user's *friends* by name
 * (not an arbitrary phone/name lookup — trip members must already be friends, docs/CLAUDE.md
 * §6.3) and adds the chosen one as a trip member. Already-added friends show "Đã là thành viên"
 * instead of an "Thêm" button.
 * @param {object} props
 * @param {string|number} props.tripId
 * @param {Array<{userId: string|number}>} props.members - current trip members, used to grey out
 *   already-added search results.
 * @param {() => void} [props.onMemberAdded] - called after a successful add, so the parent can
 *   re-fetch the member list (`TripDetailPage`'s `loadMembers`).
 */
export default function TripMemberPicker({ tripId, members, onMemberAdded }) {
  const [searchTerm, setSearchTerm] = useState("");
  const [results, setResults] = useState(null);
  const [searching, setSearching] = useState(false);
  const [addingUserId, setAddingUserId] = useState(null);

  const memberUserIds = new Set(members.map((m) => m.userId));

  async function handleSearch(value) {
    setSearching(true);
    try {
      const friends = await friendApi.searchFriends(value);
      setResults(friends);
    } catch (error) {
      message.error(extractErrorMessage(error, "Không thể tìm kiếm bạn bè"));
    } finally {
      setSearching(false);
    }
  }

  async function handleAdd(friendUserId) {
    setAddingUserId(friendUserId);
    try {
      await tripApi.addTripMember(tripId, friendUserId);
      message.success("Đã thêm thành viên");
      onMemberAdded?.();
    } catch (error) {
      message.error(extractErrorMessage(error, "Không thể thêm thành viên (chỉ thêm được bạn bè)"));
    } finally {
      setAddingUserId(null);
    }
  }

  return (
    <div>
      <Input.Search
        placeholder="Tìm bạn bè theo tên để thêm vào chuyến đi"
        value={searchTerm}
        onChange={(e) => setSearchTerm(e.target.value)}
        onSearch={handleSearch}
        loading={searching}
        style={{ marginBottom: 12 }}
      />
      {results && (
        results.length === 0 ? (
          <Empty description="Không tìm thấy bạn bè phù hợp" style={{ margin: "12px 0" }} />
        ) : (
          <List
            size="small"
            dataSource={results}
            style={{ marginBottom: 12 }}
            renderItem={(friend) => (
              <List.Item
                actions={[
                  memberUserIds.has(friend.userId) ? (
                    <Typography.Text key="added" type="secondary">Đã là thành viên</Typography.Text>
                  ) : (
                    <Button
                      key="add"
                      type="link"
                      loading={addingUserId === friend.userId}
                      onClick={() => handleAdd(friend.userId)}
                    >
                      Thêm
                    </Button>
                  ),
                ]}
              >
                <List.Item.Meta avatar={<Avatar icon={<UserOutlined />} />} title={friend.displayName} />
              </List.Item>
            )}
          />
        )
      )}
    </div>
  );
}
