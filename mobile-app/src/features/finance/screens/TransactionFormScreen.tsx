import React, { useEffect, useMemo, useState } from "react";
import { ScrollView, StyleSheet, View } from "react-native";
import { Button, Chip, Menu, SegmentedButtons, Text, TextInput } from "react-native-paper";
import type { NativeStackScreenProps } from "@react-navigation/native-stack";
import type { FinanceStackParamList } from "../../../navigation/types";
import { useFinance } from "../FinanceContext";
import CurrencyInput from "../../../components/common/CurrencyInput";
import ErrorText from "../../../components/common/ErrorText";
import MutedText from "../../../components/common/MutedText";
import { useAppTheme } from "../../../theme";
import type { TransactionKind } from "../types";

type Props = NativeStackScreenProps<FinanceStackParamList, "TransactionForm">;

const CURRENCIES = ["VND", "USD", "EUR", "THB", "JPY", "KRW", "SGD"];

/**
 * Create/edit form for one personal-finance transaction (`FinanceStackParamList.TransactionForm`,
 * pushed from `TransactionListScreen`'s FAB or by tapping a `TransactionCard`).
 *
 * `route.params.transactionId` decides the mode: omitted creates a new transaction, present loads
 * that row from `useFinance().transactions` (already in memory — it comes from local SQLite, not a
 * network call) and edits it in place. All writes go through `FinanceContext`, which persists to
 * SQLite immediately and kicks off a background sync — this screen itself never touches the
 * network or the database directly.
 */
export default function TransactionFormScreen({ route, navigation }: Props) {
  const { transactionId } = route.params;
  const isEditing = Boolean(transactionId);
  const { transactions, categories, createTransaction, editTransaction, removeTransaction } = useFinance();
  const { colors } = useAppTheme();

  const existing = useMemo(
    () => (transactionId ? transactions.find((t) => t.id === transactionId) : undefined),
    [transactions, transactionId]
  );

  const [kind, setKind] = useState<TransactionKind>("EXPENSE");
  const [amount, setAmount] = useState<number | undefined>(undefined);
  const [currency, setCurrency] = useState("VND");
  const [currencyMenuOpen, setCurrencyMenuOpen] = useState(false);
  const [categoryId, setCategoryId] = useState<string | null>(null);
  const [note, setNote] = useState("");
  const [error, setError] = useState<string | null>(null);
  const [saving, setSaving] = useState(false);

  // Populate once the row is available (it comes from local storage, so effectively immediately).
  useEffect(() => {
    if (!existing) {
      return;
    }
    setKind(existing.kind);
    setAmount(existing.amount);
    setCurrency(existing.currency);
    setCategoryId(existing.categoryId);
    setNote(existing.note ?? "");
  }, [existing]);

  // A category belongs to one kind, so switching Thu/Chi must drop a now-invalid selection —
  // otherwise the user could file an expense under "Lương" (the server rejects it anyway).
  const availableCategories = useMemo(
    () => categories.filter((category) => category.kind === kind),
    [categories, kind]
  );
  useEffect(() => {
    if (categoryId && !availableCategories.some((category) => category.id === categoryId)) {
      setCategoryId(null);
    }
  }, [availableCategories, categoryId]);

  async function handleSave() {
    setError(null);
    if (amount === undefined || amount <= 0) {
      setError("Vui lòng nhập số tiền lớn hơn 0");
      return;
    }

    setSaving(true);
    try {
      const input = { kind, amount, currency, categoryId, note: note.trim() || null };
      if (isEditing && transactionId) {
        await editTransaction(transactionId, input);
      } else {
        await createTransaction(input);
      }
      navigation.goBack();
    } catch (e) {
      setError(e instanceof Error ? e.message : "Không thể lưu giao dịch");
    } finally {
      setSaving(false);
    }
  }

  async function handleDelete() {
    if (!transactionId) {
      return;
    }
    setSaving(true);
    try {
      await removeTransaction(transactionId);
      navigation.goBack();
    } catch (e) {
      setError(e instanceof Error ? e.message : "Không thể xoá giao dịch");
    } finally {
      setSaving(false);
    }
  }

  return (
    <ScrollView contentContainerStyle={styles.container}>
      <SegmentedButtons
        value={kind}
        onValueChange={(value) => setKind(value as TransactionKind)}
        style={styles.field}
        buttons={[
          { value: "EXPENSE", label: "Khoản chi", icon: "cash-minus" },
          { value: "INCOME", label: "Khoản thu", icon: "cash-plus" },
        ]}
      />

      <View style={styles.field}>
        <CurrencyInput value={amount} onChange={setAmount} label="Số tiền" />
      </View>

      <Menu
        visible={currencyMenuOpen}
        onDismiss={() => setCurrencyMenuOpen(false)}
        anchor={
          <Button mode="outlined" onPress={() => setCurrencyMenuOpen(true)} style={styles.field}>
            Tiền tệ: {currency}
          </Button>
        }
      >
        {CURRENCIES.map((code) => (
          <Menu.Item
            key={code}
            title={code}
            onPress={() => {
              setCurrency(code);
              setCurrencyMenuOpen(false);
            }}
          />
        ))}
      </Menu>

      <Text variant="labelLarge" style={styles.label}>
        Danh mục
      </Text>
      {availableCategories.length === 0 ? (
        <MutedText style={styles.field}>Chưa có danh mục nào cho loại này</MutedText>
      ) : (
        <View style={styles.chipRow}>
          {availableCategories.map((category) => (
            <Chip
              key={category.id}
              icon={category.icon ?? undefined}
              selected={categoryId === category.id}
              showSelectedCheck={false}
              onPress={() => setCategoryId(categoryId === category.id ? null : category.id)}
              style={styles.chip}
            >
              {category.name}
            </Chip>
          ))}
        </View>
      )}

      <TextInput
        mode="outlined"
        label="Ghi chú (tuỳ chọn)"
        value={note}
        onChangeText={setNote}
        maxLength={500}
        style={styles.field}
      />

      <ErrorText>{error}</ErrorText>

      <Button mode="contained" onPress={handleSave} loading={saving} style={styles.field}>
        {isEditing ? "Lưu thay đổi" : "Thêm giao dịch"}
      </Button>

      {isEditing ? (
        <Button mode="outlined" textColor={colors.error} onPress={handleDelete}>
          Xoá giao dịch
        </Button>
      ) : null}
    </ScrollView>
  );
}

const styles = StyleSheet.create({
  container: { padding: 16 },
  field: { marginBottom: 12 },
  label: { marginBottom: 8 },
  chipRow: { flexDirection: "row", flexWrap: "wrap", gap: 8, marginBottom: 16 },
  chip: { marginBottom: 4 },
});
