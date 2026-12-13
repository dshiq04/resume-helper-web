import { useState } from "react";
import { App as AntdApp, Empty, Input, Modal, Spin } from "antd";
import { IdcardOutlined, RightOutlined, SearchOutlined, TeamOutlined } from "@ant-design/icons";
import { profileApi, type DirectoryUser } from "../../api/profile";
import { errorMessage } from "../../utils/errors";
import { useProfileText } from "./useProfileText";

/**
 * 「查询他人」弹窗：输入用户 ID（或用户名 / 昵称），列出匹配账号并进入对方公开个人主页。
 */
export function UserSearchModal({ open, onClose }: { open: boolean; onClose: () => void }) {
  const { message } = AntdApp.useApp();
  const pt = useProfileText();
  const [keyword, setKeyword] = useState("");
  const [items, setItems] = useState<DirectoryUser[]>([]);
  const [loading, setLoading] = useState(false);
  const [searched, setSearched] = useState(false);

  const close = () => {
    setKeyword("");
    setItems([]);
    setSearched(false);
    onClose();
  };

  const search = async (value: string) => {
    const text = value.trim();
    if (!text) {
      message.warning(pt("请输入用户 ID、用户名或昵称"));
      return;
    }
    setLoading(true);
    setSearched(true);
    try {
      setItems(await profileApi.searchUsers(text));
    } catch (error) {
      message.error(errorMessage(error));
      setItems([]);
    } finally {
      setLoading(false);
    }
  };

  const openProfile = (user: DirectoryUser) => {
    close();
    window.open(`/u/${user.userId}`, "_blank", "noopener");
  };

  return (
    <Modal
      open={open}
      onCancel={close}
      title={
        <span className="user-search-title">
          <TeamOutlined /> {pt("查询他人")}
        </span>
      }
      footer={null}
      width={560}
      destroyOnHidden
      className="user-search-modal"
    >
      <p className="user-search-hint">
        {pt("输入对方的用户 ID 可精确查找，也支持用户名或昵称模糊搜索；点击结果进入对方的公开个人主页。")}
      </p>
      <Input.Search
        autoFocus
        allowClear
        size="large"
        value={keyword}
        placeholder={pt("输入用户 ID / 用户名 / 昵称")}
        enterButton={
          <>
            <SearchOutlined /> {pt("搜索")}
          </>
        }
        onChange={(event) => setKeyword(event.target.value)}
        onSearch={(value) => void search(value)}
        loading={loading}
      />

      <div className="user-search-results">
        {loading ? (
          <div className="user-search-loading">
            <Spin />
          </div>
        ) : items.length > 0 ? (
          items.map((user) => (
            <button
              key={user.userId}
              type="button"
              className="user-search-item"
              onClick={() => openProfile(user)}
            >
              <span className="user-search-avatar">
                {user.avatarUrl ? (
                  <img src={user.avatarUrl} alt={user.displayName} />
                ) : (
                  user.displayName.slice(0, 1)
                )}
              </span>
              <span className="user-search-info">
                <strong>{user.displayName}</strong>
                <em>@{user.username}</em>
                <span className="user-search-tags">
                  <span>
                    <IdcardOutlined /> {user.userId}
                  </span>
                  {user.jobStatus === "student" ? <span>{pt("学生")}</span> : user.company ? <span>{pt("职场人")}</span> : null}
                  {user.school && <span>{user.school}</span>}
                  {user.company && <span>{user.company}</span>}
                  {user.targetPosition && <span>{user.targetPosition}</span>}
                </span>
              </span>
              <RightOutlined className="user-search-arrow" />
            </button>
          ))
        ) : searched ? (
          <Empty image={Empty.PRESENTED_IMAGE_SIMPLE} description={pt("没有找到匹配的用户")} />
        ) : (
          <div className="user-search-placeholder">
            <SearchOutlined />
            <span>{pt("搜索结果会显示在这里")}</span>
          </div>
        )}
      </div>
    </Modal>
  );
}
