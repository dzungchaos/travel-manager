import { useEffect, useState } from "react";
import { Button, Drawer, Empty, Form, Input, List, Popconfirm, Radio, Space, Typography, message } from "antd";
import * as financeApi from "../../../api/financeApi";
import { extractErrorMessage } from "../../../utils/errorMessage";

/**
 * Personal-finance category CRUD drawer, opened from `FinancePage`'s "Quản lý danh mục" button.
 * Lets the user switch between viewing Chi/Thu categories, edit a category's name inline, or
 * add a new one under the currently-selected kind (kind and icon aren't user-editable from this
 * UI — kept as-is on edit, `null` on create).
 * @param {object} props
 * @param {boolean} props.open
 * @param {Array<{id, name, kind: "INCOME"|"EXPENSE", icon: string|null}>} props.categories - full list.
 * @param {() => void} props.onClose
 * @param {() => void} props.onChanged - called after every successful create/update/delete, so
 *   the parent can re-fetch categories (`FinancePage`'s `reloadCategories`) and dependent data
 *   (transactions/summary, since a renamed/deleted category affects both).
 */
export default function CategoryManagerDrawer({ open, categories, onClose, onChanged }) {
  const [form] = Form.useForm();
  const [editing, setEditing] = useState(null);
  const [kindFilter, setKindFilter] = useState("EXPENSE");
  const [saving, setSaving] = useState(false);

  // Resets the edit/create form whenever the drawer opens, so it never shows a stale edit
  // target from the previous time it was opened. No fetch here — `categories` comes from the parent.
  useEffect(() => {
    if (open) {
      setEditing(null);
      form.resetFields();
    }
  }, [open, form]);

  function startEdit(category) {
    setEditing(category);
    form.setFieldsValue({ name: category.name });
  }

  function startCreate() {
    setEditing(null);
    form.resetFields();
  }

  async function handleFinish(values) {
    setSaving(true);
    try {
      if (editing) {
        // icon: keep whatever mobile-app set (web has no icon picker of its own) rather than
        // wiping it — the field is still meaningful there even though this UI doesn't render it.
        await financeApi.updateCategory(editing.id, { name: values.name, kind: editing.kind, icon: editing.icon });
        message.success("Đã lưu thay đổi");
      } else {
        await financeApi.createCategory({ name: values.name, kind: kindFilter, icon: null });
        message.success("Đã thêm danh mục");
      }
      form.resetFields();
      setEditing(null);
      onChanged();
    } catch (error) {
      message.error(extractErrorMessage(error, "Không thể lưu danh mục"));
    } finally {
      setSaving(false);
    }
  }

  async function handleDelete(id) {
    try {
      await financeApi.deleteCategory(id);
      message.success("Đã xoá danh mục");
      onChanged();
    } catch (error) {
      message.error(extractErrorMessage(error, "Không thể xoá danh mục"));
    }
  }

  const visible = categories.filter((c) => c.kind === kindFilter);

  return (
    <Drawer title="Quản lý danh mục" open={open} onClose={onClose} size="large" styles={{ body: { maxWidth: 420 } }}>
      <Radio.Group
        value={kindFilter}
        onChange={(e) => {
          setKindFilter(e.target.value);
          startCreate();
        }}
        style={{ marginBottom: 16 }}
      >
        <Radio.Button value="EXPENSE">Danh mục chi</Radio.Button>
        <Radio.Button value="INCOME">Danh mục thu</Radio.Button>
      </Radio.Group>

      <List
        dataSource={visible}
        locale={{ emptyText: <Empty description="Chưa có danh mục nào" /> }}
        renderItem={(category) => (
          <List.Item
            actions={[
              <a key="edit" onClick={() => startEdit(category)}>
                Sửa
              </a>,
              <Popconfirm key="delete" title="Xoá danh mục này?" onConfirm={() => handleDelete(category.id)} okText="Xoá" cancelText="Huỷ">
                <a>Xoá</a>
              </Popconfirm>,
            ]}
          >
            {category.name}
          </List.Item>
        )}
      />

      <Typography.Title level={5} style={{ marginTop: 24 }}>
        {editing ? `Sửa "${editing.name}"` : "Thêm danh mục mới"}
      </Typography.Title>
      <Form form={form} layout="inline" onFinish={handleFinish}>
        <Form.Item name="name" rules={[{ required: true, message: "Nhập tên danh mục" }]} style={{ flex: 1 }}>
          <Input placeholder="Tên danh mục" style={{ width: "100%" }} />
        </Form.Item>
        <Form.Item>
          <Space>
            <Button type="primary" htmlType="submit" loading={saving}>
              {editing ? "Lưu" : "Thêm"}
            </Button>
            {editing && <Button onClick={startCreate}>Huỷ</Button>}
          </Space>
        </Form.Item>
      </Form>
    </Drawer>
  );
}
