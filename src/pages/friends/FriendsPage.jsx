import { useCallback, useEffect, useRef, useState } from "react";
import { Avatar, Button, Card, Empty, Input, List, Modal, Tabs, Typography, message } from "antd";
import { PlusOutlined, UserOutlined } from "@ant-design/icons";
import * as friendApi from "../../api/friendApi";
import * as userApi from "../../api/userApi";
import { extractErrorMessage } from "../../utils/errorMessage";
import LoadingSpinner from "../../components/common/LoadingSpinner";

/**
 * The "Bạn bè" screen — route `/friends`. Two tabs: accepted friends (with "Hủy kết bạn") and
 * pending incoming requests (with "Chấp nhận"/"Từ chối"). A modal, opened via "Gửi lời mời",
 * implements the search-then-confirm friend-request flow: type a phone number, look it up
 * (`userApi.searchByPhone`), confirm the displayed name, then send the request.
 *
 * Side effects: loads friends + pending requests in parallel on mount, and again after every
 * mutation (accept/reject/unfriend/send).
 *
 * Cleanup: `isMountedRef` guards `loadAll`'s state updates so a response arriving after this
 * page unmounts (e.g. the user navigates away while the initial load is in flight) never calls
 * `setFriends`/`setPendingRequests`/`setLoading` — see feedback_coding_principles.md.
 */
export default function FriendsPage() {
  const [friends, setFriends] = useState([]);
  const [pendingRequests, setPendingRequests] = useState([]);
  const [loading, setLoading] = useState(true);

  const [modalOpen, setModalOpen] = useState(false);
  const [searchPhone, setSearchPhone] = useState("");
  const [searching, setSearching] = useState(false);
  const [searchResult, setSearchResult] = useState(null);
  const [searchError, setSearchError] = useState(null);
  const [sending, setSending] = useState(false);

  const isMountedRef = useRef(true);
  useEffect(
    () => () => {
      isMountedRef.current = false;
    },
    []
  );

  const loadAll = useCallback(async () => {
    setLoading(true);
    try {
      const [friendList, requestList] = await Promise.all([
        friendApi.listFriends(),
        friendApi.listPendingRequests(),
      ]);
      if (isMountedRef.current) {
        setFriends(friendList);
        setPendingRequests(requestList);
      }
    } catch (error) {
      if (isMountedRef.current) {
        message.error(extractErrorMessage(error, "Không thể tải danh sách bạn bè"));
      }
    } finally {
      if (isMountedRef.current) setLoading(false);
    }
  }, []);

  useEffect(() => {
    loadAll();
  }, [loadAll]);

  function openModal() {
    setSearchPhone("");
    setSearchResult(null);
    setSearchError(null);
    setModalOpen(true);
  }

  async function handleSearch(phone) {
    if (!phone) return;
    setSearching(true);
    setSearchResult(null);
    setSearchError(null);
    try {
      const found = await userApi.searchByPhone(phone);
      setSearchResult(found);
    } catch (error) {
      setSearchError(extractErrorMessage(error, "Không tìm thấy người dùng với số điện thoại này"));
    } finally {
      setSearching(false);
    }
  }

  async function handleConfirmSend() {
    setSending(true);
    try {
      await friendApi.sendFriendRequest({ phoneNumber: searchPhone });
      message.success("Đã gửi lời mời kết bạn");
      setModalOpen(false);
      loadAll();
    } catch (error) {
      message.error(extractErrorMessage(error, "Không thể gửi lời mời"));
    } finally {
      setSending(false);
    }
  }

  async function handleAccept(friendshipId) {
    try {
      await friendApi.acceptFriendRequest(friendshipId);
      message.success("Đã chấp nhận lời mời");
      loadAll();
    } catch (error) {
      message.error(extractErrorMessage(error, "Không thể chấp nhận lời mời"));
    }
  }

  async function handleReject(friendshipId) {
    try {
      await friendApi.rejectFriendRequest(friendshipId);
      message.info("Đã từ chối lời mời");
      loadAll();
    } catch (error) {
      message.error(extractErrorMessage(error, "Không thể từ chối lời mời"));
    }
  }

  async function handleUnfriend(friendshipId) {
    try {
      await friendApi.unfriend(friendshipId);
      message.info("Đã hủy kết bạn");
      loadAll();
    } catch (error) {
      message.error(extractErrorMessage(error, "Không thể hủy kết bạn"));
    }
  }

  if (loading) return <LoadingSpinner />;

  const tabItems = [
    {
      key: "friends",
      label: `Bạn bè (${friends.length})`,
      children: friends.length === 0 ? (
        <Empty description="Chưa có bạn bè nào" />
      ) : (
        <List
          itemLayout="horizontal"
          dataSource={friends}
          renderItem={(friend) => (
            <List.Item
              actions={[
                <Button key="unfriend" danger type="link" onClick={() => handleUnfriend(friend.friendshipId)}>
                  Hủy kết bạn
                </Button>,
              ]}
            >
              <List.Item.Meta
                avatar={<Avatar icon={<UserOutlined />} />}
                title={friend.displayName}
                description={friend.phoneNumber}
              />
            </List.Item>
          )}
        />
      ),
    },
    {
      key: "requests",
      label: `Lời mời đang chờ (${pendingRequests.length})`,
      children: pendingRequests.length === 0 ? (
        <Empty description="Không có lời mời nào" />
      ) : (
        <List
          itemLayout="horizontal"
          dataSource={pendingRequests}
          renderItem={(request) => (
            <List.Item
              actions={[
                <Button key="accept" type="link" onClick={() => handleAccept(request.friendshipId)}>
                  Chấp nhận
                </Button>,
                <Button key="reject" danger type="link" onClick={() => handleReject(request.friendshipId)}>
                  Từ chối
                </Button>,
              ]}
            >
              <List.Item.Meta
                avatar={<Avatar icon={<UserOutlined />} />}
                title={request.displayName}
                description={request.phoneNumber}
              />
            </List.Item>
          )}
        />
      ),
    },
  ];

  return (
    <Card
      title="Bạn bè"
      extra={
        <Button type="primary" icon={<PlusOutlined />} onClick={openModal}>
          Gửi lời mời
        </Button>
      }
    >
      <Tabs items={tabItems} />

      <Modal title="Gửi lời mời kết bạn" open={modalOpen} onCancel={() => setModalOpen(false)} footer={null} destroyOnHidden>
        <Typography.Paragraph type="secondary">Nhập số điện thoại để tìm người bạn muốn kết bạn.</Typography.Paragraph>
        <Input.Search
          placeholder="Số điện thoại"
          value={searchPhone}
          onChange={(e) => {
            setSearchPhone(e.target.value);
            setSearchResult(null);
            setSearchError(null);
          }}
          onSearch={handleSearch}
          loading={searching}
          enterButton="Tìm kiếm"
        />

        {searchError && (
          <Typography.Paragraph type="danger" style={{ marginTop: 12 }}>
            {searchError}
          </Typography.Paragraph>
        )}

        {searchResult && (
          <div style={{ marginTop: 16, display: "flex", alignItems: "center", gap: 12 }}>
            <Avatar src={searchResult.avatarUrl} icon={<UserOutlined />} />
            <Typography.Text strong style={{ flex: 1 }}>
              {searchResult.displayName}
            </Typography.Text>
            <Button type="primary" loading={sending} onClick={handleConfirmSend}>
              Gửi lời mời
            </Button>
          </div>
        )}
      </Modal>
    </Card>
  );
}
