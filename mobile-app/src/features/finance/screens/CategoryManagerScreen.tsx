import React, { useMemo, useState } from "react";
import { FlatList, StyleSheet, View } from "react-native";
import { Button, Dialog, FAB, List, Portal, SegmentedButtons, Snackbar, TextInput } from "react-native-paper";
import { MaterialCommunityIcons } from "@expo/vector-icons";
import { useFinance } from "../FinanceContext";
import { newCategory } from "../financeFactories";
import EmptyState from "../../../components/common/EmptyState";
import ErrorText from "../../../components/common/ErrorText";
import { useAppTheme } from "../../../theme";
import type { FinanceCategory, TransactionKind } from "../types";

/** A small, deliberately fixed set — enough variety to distinguish categories at a glance without
 * building a full icon picker for a personal-scale app. */
const ICON_CHOICES = [
  "silverware-fork-knife", "bus", "cart-outline", "file-document-outline", "heart-pulse",
  "gamepad-variant-outline", "home-outline", "school-outline", "gift-outline", "cash-multiple",
  "wallet-outline", "dots-horizontal",
] as const;

/**
 * Category CRUD screen (`FinanceStackParamList.CategoryManager`, opened from the shape-outline icon
 * in `TransactionListScreen`'s header). Filtered by kind (Thu/Chi) since a category belongs to
 * exactly one — a small fixed icon set (`ICON_CHOICES`) stands in for a full picker, appropriate at
 * this app's personal scale. All writes go through `useFinance()` (`saveCategory`/`removeCategory`),
 * so they hit local SQLite immediately and sync in the background like every other finance
 * mutation; deleting a category never rewrites transactions that already reference it (they keep
 * showing its old name — see `financeSummary.ts`).
 */
export default function CategoryManagerScreen() {
  const { categories, saveCategory, removeCategory } = useFinance();
  const { colors } = useAppTheme();

  const [kindFilter, setKindFilter] = useState<TransactionKind>("EXPENSE");
  const [editing, setEditing] = useState<FinanceCategory | null>(null);
  const [dialogOpen, setDialogOpen] = useState(false);
  const [name, setName] = useState("");
  const [icon, setIcon] = useState<string>(ICON_CHOICES[0]);
  const [error, setError] = useState<string | null>(null);
  const [snackbar, setSnackbar] = useState<string | null>(null);
  const [saving, setSaving] = useState(false);

  const visible = useMemo(
    () => categories.filter((category) => category.kind === kindFilter),
    [categories, kindFilter]
  );

  function openCreate() {
    setEditing(null);
    setName("");
    setIcon(ICON_CHOICES[0]);
    setError(null);
    setDialogOpen(true);
  }

  function openEdit(category: FinanceCategory) {
    setEditing(category);
    setName(category.name);
    setIcon(category.icon ?? ICON_CHOICES[0]);
    setError(null);
    setDialogOpen(true);
  }

  async function handleSave() {
    const trimmed = name.trim();
    if (!trimmed) {
      setError("Vui lòng nhập tên danh mục");
      return;
    }

    // Editing keeps the row's identity (so existing transactions stay attached); creating mints a
    // fresh client-generated id via the factory.
    const category: FinanceCategory = editing
      ? { ...editing, name: trimmed, icon }
      : newCategory({ name: trimmed, kind: kindFilter, icon });

    setSaving(true);
    try {
      await saveCategory(category);
      setDialogOpen(false);
    } catch (e) {
      setError(e instanceof Error ? e.message : "Không thể lưu danh mục");
    } finally {
      setSaving(false);
    }
  }

  async function handleDelete(id: string) {
    try {
      await removeCategory(id);
    } catch (e) {
      setSnackbar(e instanceof Error ? e.message : "Không thể xoá danh mục");
    }
  }

  return (
    <View style={styles.flex}>
      <SegmentedButtons
        value={kindFilter}
        onValueChange={(value) => setKindFilter(value as TransactionKind)}
        style={styles.filter}
        buttons={[
          { value: "EXPENSE", label: "Danh mục chi" },
          { value: "INCOME", label: "Danh mục thu" },
        ]}
      />

      <FlatList
        data={visible}
        keyExtractor={(item) => item.id}
        ListEmptyComponent={<EmptyState message="Chưa có danh mục nào" icon="shape-outline" />}
        renderItem={({ item }) => (
          <List.Item
            title={item.name}
            left={(props) => (
              <MaterialCommunityIcons
                {...props}
                name={(item.icon as never) ?? "shape-outline"}
                size={24}
                color={colors.onSurfaceVariant}
              />
            )}
            right={() => (
              <View style={styles.actions}>
                <Button compact onPress={() => openEdit(item)}>
                  Sửa
                </Button>
                <Button compact textColor={colors.error} onPress={() => handleDelete(item.id)}>
                  Xoá
                </Button>
              </View>
            )}
          />
        )}
      />

      <FAB icon="plus" label="Thêm danh mục" style={styles.fab} onPress={openCreate} />

      <Portal>
        <Dialog visible={dialogOpen} onDismiss={() => setDialogOpen(false)}>
          <Dialog.Title>{editing ? "Sửa danh mục" : "Thêm danh mục"}</Dialog.Title>
          <Dialog.Content>
            <TextInput mode="outlined" label="Tên danh mục" value={name} onChangeText={setName} maxLength={100} />
            <View style={styles.iconGrid}>
              {ICON_CHOICES.map((choice) => (
                <MaterialCommunityIcons
                  key={choice}
                  name={choice as never}
                  size={28}
                  onPress={() => setIcon(choice)}
                  color={choice === icon ? colors.primary : colors.onSurfaceVariant}
                  style={[
                    styles.iconChoice,
                    choice === icon ? { backgroundColor: colors.primaryContainer } : null,
                  ]}
                />
              ))}
            </View>
            <ErrorText>{error}</ErrorText>
          </Dialog.Content>
          <Dialog.Actions>
            <Button onPress={() => setDialogOpen(false)}>Huỷ</Button>
            <Button onPress={handleSave} loading={saving} disabled={saving}>
              Lưu
            </Button>
          </Dialog.Actions>
        </Dialog>
      </Portal>

      <Snackbar visible={!!snackbar} onDismiss={() => setSnackbar(null)} duration={3000}>
        {snackbar}
      </Snackbar>
    </View>
  );
}

const styles = StyleSheet.create({
  flex: { flex: 1 },
  filter: { margin: 12 },
  actions: { flexDirection: "row", alignItems: "center" },
  fab: { position: "absolute", right: 16, bottom: 16 },
  iconGrid: { flexDirection: "row", flexWrap: "wrap", gap: 12, marginTop: 16 },
  iconChoice: { padding: 8, borderRadius: 8 },
});
