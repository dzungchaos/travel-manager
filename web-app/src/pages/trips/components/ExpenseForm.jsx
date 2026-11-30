import { useState } from "react";
import { Button, Checkbox, DatePicker, Form, Input, Radio, Select, Space, Switch, Typography, message } from "antd";
import * as expenseApi from "../../../api/expenseApi";
import CurrencyInput from "../../../components/common/CurrencyInput";
import { EXPENSE_CATEGORIES } from "../../../utils/expenseCategories";
import { extractErrorMessage } from "../../../utils/errorMessage";

const CURRENCIES = ["VND", "USD", "EUR", "THB", "JPY", "KRW", "SGD"];

/**
 * Expense-creation form — the top of the "Chi tiêu" tab in `TripDetailPage`. Covers the full
 * create-expense flow from docs/CLAUDE.md §6.4: title, amount + currency, an optional category
 * (left blank to let the backend auto-suggest one from the title), payer, optional "spent at"
 * (defaults to now server-side if left blank), equal-vs-custom split, and an optional linked
 * place (existing or created inline).
 * @param {object} props
 * @param {string|number} props.tripId
 * @param {Array<{userId: string|number, displayName: string}>} props.members - trip members,
 *   used to populate the payer/participant/custom-split pickers.
 * @param {Array<{id: string|number, name: string}>} props.places - trip places, used to
 *   populate the "existing place" picker when attaching a place.
 * @param {string} props.defaultCurrency - the trip's default currency, used as the form's
 *   initial currency value.
 * @param {() => void} [props.onCreated] - called after a successful submit (form is reset first),
 *   so the parent can re-fetch expenses/places/settlement (`TripDetailPage.handleExpenseCreated`).
 */
export default function ExpenseForm({ tripId, members, places, defaultCurrency, onCreated }) {
  const [form] = Form.useForm();
  const [splitType, setSplitType] = useState("EQUAL");
  const [attachPlace, setAttachPlace] = useState(false);
  const [placeMode, setPlaceMode] = useState("EXISTING");
  const [submitting, setSubmitting] = useState(false);

  const memberOptions = members.map((m) => ({ value: m.userId, label: m.displayName }));

  async function handleFinish(values) {
    const amount = values.amount;
    let splits;
    let participantUserIds;

    if (splitType === "CUSTOM") {
      splits = Object.entries(values.customSplits || {})
        .filter(([, amt]) => amt !== undefined && amt !== null && amt !== 0)
        .map(([userId, amt]) => ({ userId: Number(userId), amount: amt }));
      if (splits.length === 0) {
        message.error("Vui lòng nhập số tiền chia cho ít nhất 1 người");
        return;
      }
    } else {
      participantUserIds = values.participants && values.participants.length > 0 ? values.participants : undefined;
    }

    let placeId;
    let newPlace;
    if (attachPlace) {
      if (placeMode === "EXISTING") {
        placeId = values.placeId;
      } else {
        newPlace = { name: values.newPlaceName, note: values.newPlaceNote, googleMapsUrl: values.newPlaceUrl };
      }
    }

    setSubmitting(true);
    try {
      await expenseApi.createExpense(tripId, {
        title: values.title,
        amount,
        currency: values.currency,
        category: values.category || undefined,
        paidBy: values.paidBy,
        splits,
        participantUserIds,
        spentAt: values.spentAt ? values.spentAt.toISOString() : undefined,
        placeId,
        newPlace,
      });
      message.success("Đã thêm khoản chi");
      form.resetFields();
      setSplitType("EQUAL");
      setAttachPlace(false);
      onCreated?.();
    } catch (error) {
      message.error(extractErrorMessage(error, "Không thể thêm khoản chi"));
    } finally {
      setSubmitting(false);
    }
  }

  return (
    <Form
      form={form}
      layout="vertical"
      onFinish={handleFinish}
      initialValues={{ currency: defaultCurrency, paidBy: members[0]?.userId }}
    >
      <Form.Item label="Tên khoản chi" name="title" rules={[{ required: true, message: "Vui lòng nhập tên khoản chi" }]}>
        <Input placeholder="VD: Ăn tối nhà hàng, taxi sân bay..." />
      </Form.Item>

      <Space.Compact style={{ width: "100%" }}>
        <Form.Item
          label="Số tiền"
          name="amount"
          rules={[{ required: true, message: "Vui lòng nhập số tiền" }]}
          style={{ flex: 2 }}
        >
          <CurrencyInput />
        </Form.Item>
        <Form.Item label="Tiền tệ" name="currency" style={{ flex: 1 }}>
          <Select options={CURRENCIES.map((c) => ({ value: c, label: c }))} />
        </Form.Item>
      </Space.Compact>

      <Form.Item label="Phân loại (bỏ trống để hệ thống tự gợi ý)" name="category">
        <Select allowClear placeholder="Tự động gợi ý theo tên khoản chi" options={EXPENSE_CATEGORIES} />
      </Form.Item>

      <Form.Item label="Người trả" name="paidBy" rules={[{ required: true, message: "Vui lòng chọn người trả" }]}>
        <Select options={memberOptions} />
      </Form.Item>

      <Form.Item label="Thời điểm chi (để trống = hiện tại)" name="spentAt">
        <DatePicker showTime style={{ width: "100%" }} />
      </Form.Item>

      <Form.Item label="Cách chia tiền">
        <Radio.Group value={splitType} onChange={(e) => setSplitType(e.target.value)}>
          <Radio.Button value="EQUAL">Chia đều</Radio.Button>
          <Radio.Button value="CUSTOM">Chia tùy chỉnh</Radio.Button>
        </Radio.Group>
      </Form.Item>

      {splitType === "EQUAL" ? (
        <Form.Item label="Chia đều cho (bỏ trống = tất cả thành viên)" name="participants">
          <Checkbox.Group options={memberOptions} />
        </Form.Item>
      ) : (
        <>
          <Typography.Text type="secondary">Nhập số tiền từng người phải trả (tổng phải khớp số tiền khoản chi):</Typography.Text>
          {members.map((m) => (
            <Form.Item key={m.userId} label={m.displayName} name={["customSplits", m.userId]} style={{ marginTop: 8 }}>
              <CurrencyInput />
            </Form.Item>
          ))}
        </>
      )}

      <Form.Item label="Gắn địa điểm">
        <Switch checked={attachPlace} onChange={setAttachPlace} />
      </Form.Item>

      {attachPlace && (
        <>
          <Radio.Group value={placeMode} onChange={(e) => setPlaceMode(e.target.value)} style={{ marginBottom: 12 }}>
            <Radio.Button value="EXISTING">Chọn địa điểm có sẵn</Radio.Button>
            <Radio.Button value="NEW">Tạo địa điểm mới</Radio.Button>
          </Radio.Group>

          {placeMode === "EXISTING" ? (
            <Form.Item label="Địa điểm" name="placeId" rules={[{ required: attachPlace, message: "Vui lòng chọn địa điểm" }]}>
              <Select options={places.map((p) => ({ value: p.id, label: p.name }))} />
            </Form.Item>
          ) : (
            <>
              <Form.Item label="Tên địa điểm" name="newPlaceName" rules={[{ required: attachPlace, message: "Vui lòng nhập tên địa điểm" }]}>
                <Input />
              </Form.Item>
              <Form.Item label="URL Google Maps" name="newPlaceUrl" rules={[{ required: attachPlace, message: "Vui lòng nhập URL Google Maps" }]}>
                <Input placeholder="https://maps.google.com/..." />
              </Form.Item>
              <Form.Item label="Ghi chú (tùy chọn)" name="newPlaceNote">
                <Input />
              </Form.Item>
            </>
          )}
        </>
      )}

      <Form.Item>
        <Button type="primary" htmlType="submit" loading={submitting}>
          Thêm khoản chi
        </Button>
      </Form.Item>
    </Form>
  );
}
