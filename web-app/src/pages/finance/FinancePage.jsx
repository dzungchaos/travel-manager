import { useMemo, useState } from "react";
import { Button, Card, Col, Row, Space, Statistic, Tabs, Typography, message, theme } from "antd";
import { LeftOutlined, PlusOutlined, RightOutlined, SettingOutlined } from "@ant-design/icons";
import { useFinanceCategories } from "../../hooks/useFinanceCategories";
import { useFinanceTransactions } from "../../hooks/useFinanceTransactions";
import { useFinanceSummary } from "../../hooks/useFinanceSummary";
import { monthRange, formatMonthLabel } from "../../utils/monthRange";
import * as financeApi from "../../api/financeApi";
import { extractErrorMessage } from "../../utils/errorMessage";
import TransactionTable from "./components/TransactionTable";
import TransactionFilterBar from "./components/TransactionFilterBar";
import TransactionFormModal from "./components/TransactionFormModal";
import CategoryManagerDrawer from "./components/CategoryManagerDrawer";
import CategoryBreakdownChart from "./components/CategoryBreakdownChart";

/**
 * "Chi tiêu cá nhân" screen — route `/finance`. The web equivalent of mobile-app's personal
 * finance section, but **not** offline-first (unlike mobile) since web-app is always online —
 * it calls `finance-service`'s plain CRUD/summary endpoints directly instead of `/sync`
 * (docs/ARCHITECTURE.md §16.3).
 *
 * Layout: a month navigator + per-currency totals card (income/expense/net, from
 * `useFinanceSummary`), then two tabs — "Giao dịch" (`TransactionFilterBar` + `TransactionTable`,
 * from `useFinanceTransactions`) and "Thống kê" (`CategoryBreakdownChart`, sourced from the same
 * `useFinanceSummary` call's `byCategory`, split further by Thu/Chi with local `statsKind`
 * state). `TransactionFormModal` (create/edit) and `CategoryManagerDrawer` (category CRUD) are
 * rendered here and toggled via local state.
 */
export default function FinancePage() {
  const { token } = theme.useToken();
  const [monthOffset, setMonthOffset] = useState(0);
  const range = useMemo(() => monthRange(monthOffset), [monthOffset]);

  const [kindFilter, setKindFilter] = useState(undefined);
  const [categoryFilter, setCategoryFilter] = useState(undefined);
  const [statsKind, setStatsKind] = useState("EXPENSE");

  const [formOpen, setFormOpen] = useState(false);
  const [editingTransaction, setEditingTransaction] = useState(null);
  const [categoryDrawerOpen, setCategoryDrawerOpen] = useState(false);

  const { categories, reload: reloadCategories } = useFinanceCategories();
  const { transactions, loading, reload: reloadTransactions } = useFinanceTransactions({
    from: range.from,
    to: range.to,
    kind: kindFilter,
    categoryId: categoryFilter,
  });
  const { summary, reload: reloadSummary } = useFinanceSummary({ from: range.from, to: range.to });

  function refreshAll() {
    reloadTransactions();
    reloadSummary();
  }

  function openCreateForm() {
    setEditingTransaction(null);
    setFormOpen(true);
  }

  function openEditForm(transaction) {
    setEditingTransaction(transaction);
    setFormOpen(true);
  }

  async function handleDelete(id) {
    try {
      await financeApi.deleteTransaction(id);
      message.success("Đã xoá giao dịch");
      refreshAll();
    } catch (error) {
      message.error(extractErrorMessage(error, "Không thể xoá giao dịch"));
    }
  }

  const statsSlices = (summary?.byCategory ?? []).filter((slice) => slice.kind === statsKind);

  return (
    <div>
      <div style={{ display: "flex", alignItems: "center", justifyContent: "space-between", marginBottom: 16 }}>
        <Typography.Title level={3} style={{ margin: 0 }}>
          Chi tiêu cá nhân
        </Typography.Title>
        <Button icon={<SettingOutlined />} onClick={() => setCategoryDrawerOpen(true)}>
          Quản lý danh mục
        </Button>
      </div>

      <Card style={{ marginBottom: 16 }}>
        <div style={{ display: "flex", alignItems: "center", justifyContent: "center", gap: 24, marginBottom: 16 }}>
          <Button icon={<LeftOutlined />} type="text" onClick={() => setMonthOffset((v) => v - 1)} />
          <Typography.Text strong style={{ fontSize: 16 }}>
            {formatMonthLabel(monthOffset)}
          </Typography.Text>
          <Button
            icon={<RightOutlined />}
            type="text"
            disabled={monthOffset >= 0}
            onClick={() => setMonthOffset((v) => Math.min(0, v + 1))}
          />
        </div>

        {(summary?.totals ?? []).length === 0 ? (
          <Typography.Text type="secondary" style={{ display: "block", textAlign: "center" }}>
            Chưa có giao dịch trong tháng này
          </Typography.Text>
        ) : (
          <Row gutter={16}>
            {summary.totals.map((total) => (
              <Col xs={24} sm={8} key={total.currency}>
                <Row gutter={8}>
                  <Col span={8}>
                    <Statistic title={`Thu (${total.currency})`} value={total.income} styles={{ content: { color: token.colorSuccess, fontSize: 16 } }} />
                  </Col>
                  <Col span={8}>
                    <Statistic title="Chi" value={total.expense} styles={{ content: { color: token.colorError, fontSize: 16 } }} />
                  </Col>
                  <Col span={8}>
                    <Statistic
                      title="Còn lại"
                      value={total.net}
                      styles={{ content: { color: total.net >= 0 ? token.colorSuccess : token.colorError, fontSize: 16 } }}
                    />
                  </Col>
                </Row>
              </Col>
            ))}
          </Row>
        )}
      </Card>

      <Tabs
        items={[
          {
            key: "transactions",
            label: "Giao dịch",
            children: (
              <>
                <div style={{ display: "flex", justifyContent: "space-between", alignItems: "flex-start", flexWrap: "wrap", gap: 12 }}>
                  <TransactionFilterBar
                    kind={kindFilter}
                    onKindChange={setKindFilter}
                    categoryId={categoryFilter}
                    onCategoryChange={setCategoryFilter}
                    categories={categories}
                  />
                  <Button type="primary" icon={<PlusOutlined />} onClick={openCreateForm}>
                    Thêm giao dịch
                  </Button>
                </div>
                <TransactionTable
                  transactions={transactions}
                  categories={categories}
                  loading={loading}
                  onEdit={openEditForm}
                  onDelete={handleDelete}
                />
              </>
            ),
          },
          {
            key: "statistics",
            label: "Thống kê",
            children: (
              <>
                <div style={{ marginBottom: 16 }}>
                  <Space.Compact>
                    <Button type={statsKind === "EXPENSE" ? "primary" : "default"} onClick={() => setStatsKind("EXPENSE")}>
                      Chi tiêu
                    </Button>
                    <Button type={statsKind === "INCOME" ? "primary" : "default"} onClick={() => setStatsKind("INCOME")}>
                      Thu nhập
                    </Button>
                  </Space.Compact>
                </div>
                {statsSlices.length === 0 ? (
                  <Typography.Text type="secondary">Chưa có dữ liệu để thống kê trong tháng này</Typography.Text>
                ) : (
                  <CategoryBreakdownChart slices={statsSlices} />
                )}
              </>
            ),
          },
        ]}
      />

      <TransactionFormModal
        open={formOpen}
        transaction={editingTransaction}
        categories={categories}
        onClose={() => setFormOpen(false)}
        onSaved={() => {
          setFormOpen(false);
          refreshAll();
        }}
      />

      <CategoryManagerDrawer
        open={categoryDrawerOpen}
        categories={categories}
        onClose={() => setCategoryDrawerOpen(false)}
        onChanged={() => {
          reloadCategories();
          refreshAll();
        }}
      />
    </div>
  );
}
