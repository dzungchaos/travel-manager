import { useEffect } from "react";
import { Button, DatePicker, Form, Input, Modal, Radio, Select, message } from "antd";
import dayjs from "dayjs";
import * as financeApi from "../../../api/financeApi";
import CurrencyInput from "../../../components/common/CurrencyInput";
import { extractErrorMessage } from "../../../utils/errorMessage";

const CURRENCIES = ["VND", "USD", "EUR", "THB", "JPY", "KRW", "SGD"];

/**
 * Create/edit modal for a personal-finance transaction, opened from `FinancePage`'s "Thêm giao
 * dịch" button or a `TransactionTable` row's "Sửa" link.
 * @param {object} props
 * @param {boolean} props.open
 * @param {object|null} props.transaction - `null` to create; an existing row (with `id`) to edit.
 * @param {Array<{id, name, kind}>} props.categories - the full list — filtered down to the
 *   selected kind inside the form as the user flips Thu/Chi.
 * @param {() => void} props.onClose - called on cancel.
 * @param {() => void} props.onSaved - called after a successful create/update, so the parent
 *   can close the modal and re-fetch transactions/summary (`FinancePage`'s `refreshAll`).
 */
export default function TransactionFormModal({ open, transaction, categories, onClose, onSaved }) {
  const [form] = Form.useForm();
  const isEditing = Boolean(transaction);
  // Watching "kind" (rather than reading form.getFieldValue in render) is what makes the
  // category Select re-filter live as the user flips Thu/Chi.
  const kind = Form.useWatch("kind", form) ?? "EXPENSE";

  // Resets/populates the form every time the modal opens, from the `transaction` prop rather
  // than a fetch — the row was already loaded by `useFinanceTransactions` in the parent.
  useEffect(() => {
    if (!open) {
      return;
    }
    form.setFieldsValue(
      transaction
        ? {
            kind: transaction.kind,
            amount: transaction.amount,
            currency: transaction.currency,
            categoryId: transaction.categoryId ?? undefined,
            occurredAt: dayjs(transaction.occurredAt),
            note: transaction.note ?? "",
          }
        : { kind: "EXPENSE", currency: "VND", occurredAt: dayjs() }
    );
  }, [open, transaction, form]);

  // A category belongs to one kind — switching Thu/Chi must drop a selection that's no longer
  // valid, or the backend will reject the submit with "danh mục không hợp lệ".
  useEffect(() => {
    const currentCategoryId = form.getFieldValue("categoryId");
    if (!currentCategoryId) {
      return;
    }
    const stillValid = categories.some((c) => c.id === currentCategoryId && c.kind === kind);
    if (!stillValid) {
      form.setFieldValue("categoryId", undefined);
    }
  }, [kind, categories, form]);

  const categoryOptions = categories
    .filter((c) => c.kind === kind)
    .map((c) => ({ value: c.id, label: c.name }));

  async function handleFinish(values) {
    const payload = {
      kind: values.kind,
      amount: values.amount,
      currency: values.currency,
      categoryId: values.categoryId,
      occurredAt: values.occurredAt.toISOString(),
      note: values.note || undefined,
    };

    try {
      if (isEditing) {
        await financeApi.updateTransaction(transaction.id, payload);
        message.success("Đã lưu thay đổi");
      } else {
        await financeApi.createTransaction(payload);
        message.success("Đã thêm giao dịch");
      }
      onSaved();
    } catch (error) {
      message.error(extractErrorMessage(error, "Không thể lưu giao dịch"));
    }
  }

  return (
    <Modal
      title={isEditing ? "Sửa giao dịch" : "Thêm giao dịch"}
      open={open}
      onCancel={onClose}
      footer={null}
      destroyOnHidden
    >
      <Form form={form} layout="vertical" onFinish={handleFinish}>
        <Form.Item label="Loại" name="kind">
          <Radio.Group>
            <Radio.Button value="EXPENSE">Khoản chi</Radio.Button>
            <Radio.Button value="INCOME">Khoản thu</Radio.Button>
          </Radio.Group>
        </Form.Item>

        <Form.Item label="Số tiền" name="amount" rules={[{ required: true, message: "Vui lòng nhập số tiền" }]}>
          <CurrencyInput />
        </Form.Item>

        <Form.Item label="Tiền tệ" name="currency">
          <Select options={CURRENCIES.map((c) => ({ value: c, label: c }))} />
        </Form.Item>

        <Form.Item label="Danh mục (tuỳ chọn)" name="categoryId">
          <Select allowClear placeholder="Chưa phân loại" options={categoryOptions} />
        </Form.Item>

        <Form.Item label="Thời điểm" name="occurredAt" rules={[{ required: true, message: "Vui lòng chọn thời điểm" }]}>
          <DatePicker showTime style={{ width: "100%" }} />
        </Form.Item>

        <Form.Item label="Ghi chú (tuỳ chọn)" name="note">
          <Input.TextArea maxLength={500} rows={2} />
        </Form.Item>

        <Form.Item>
          <Button type="primary" htmlType="submit">
            {isEditing ? "Lưu thay đổi" : "Thêm giao dịch"}
          </Button>
        </Form.Item>
      </Form>
    </Modal>
  );
}
