import React, { useEffect, useState } from "react";
import { ScrollView, StyleSheet, View } from "react-native";
import { Button, Checkbox, Chip, Menu, SegmentedButtons, Switch, Text, TextInput } from "react-native-paper";
import ErrorText from "../../components/common/ErrorText";
import MutedText from "../../components/common/MutedText";
import type { NativeStackScreenProps } from "@react-navigation/native-stack";
import type { TripsStackParamList } from "../../navigation/types";
import * as tripApi from "../../api/tripApi";
import * as placeApi from "../../api/placeApi";
import * as expenseApi from "../../api/expenseApi";
import type { TripMember } from "../../api/tripApi";
import type { Place } from "../../api/placeApi";
import type { ExpenseCategory, ExpenseSplit } from "../../api/expenseApi";
import CurrencyInput from "../../components/common/CurrencyInput";
import DateRangePicker from "../../components/common/DateRangePicker";
import { EXPENSE_CATEGORIES, categoryLabel } from "../../utils/expenseCategories";
import { extractErrorMessage } from "../../utils/errorMessage";

type Props = NativeStackScreenProps<TripsStackParamList, "ExpenseForm">;

const CURRENCIES = ["VND", "USD", "EUR", "THB", "JPY", "KRW", "SGD"];

/**
 * Add-expense form (`TripsStackParamList.ExpenseForm`, opened from the FAB on `ExpenseListScreen`).
 * Covers the full expense business rules from mobile-app/CLAUDE.md §5: category defaults to
 * server-side auto-suggestion when left unset, equal- or custom-split between members, an optional
 * `spentAt` (blank = now, picked via `DateRangePicker` reused in single-date mode), and attaching
 * either an existing place or a brand-new one created inline (`newPlace` on the create-expense
 * request, mirrored by trip-service's own place-from-expense flow).
 *
 * On mount, loads the trip's members (to populate "người trả"/participants) and places (for the
 * "gắn địa điểm" picker) — a failure surfaces as the same inline `ErrorText` used for validation
 * errors, rather than leaving the form silently missing its member/place lists.
 */
export default function ExpenseFormScreen({ route, navigation }: Props) {
  const { tripId, defaultCurrency } = route.params;
  const [members, setMembers] = useState<TripMember[]>([]);
  const [places, setPlaces] = useState<Place[]>([]);

  const [title, setTitle] = useState("");
  const [amount, setAmount] = useState<number | undefined>(undefined);
  const [currency, setCurrency] = useState(defaultCurrency);
  const [currencyMenuOpen, setCurrencyMenuOpen] = useState(false);
  const [category, setCategory] = useState<ExpenseCategory | undefined>(undefined);
  const [categoryMenuOpen, setCategoryMenuOpen] = useState(false);
  const [paidBy, setPaidBy] = useState<number | undefined>(undefined);
  const [paidByMenuOpen, setPaidByMenuOpen] = useState(false);
  const [spentAt, setSpentAt] = useState<[string | undefined, string | undefined]>([undefined, undefined]);

  const [splitType, setSplitType] = useState<"EQUAL" | "CUSTOM">("EQUAL");
  const [participants, setParticipants] = useState<Set<number>>(new Set());
  const [customSplits, setCustomSplits] = useState<Record<number, number | undefined>>({});

  const [attachPlace, setAttachPlace] = useState(false);
  const [placeMode, setPlaceMode] = useState<"EXISTING" | "NEW">("EXISTING");
  const [placeId, setPlaceId] = useState<number | undefined>(undefined);
  const [placeMenuOpen, setPlaceMenuOpen] = useState(false);
  const [newPlaceName, setNewPlaceName] = useState("");
  const [newPlaceUrl, setNewPlaceUrl] = useState("");
  const [newPlaceNote, setNewPlaceNote] = useState("");

  const [error, setError] = useState<string | null>(null);
  const [submitting, setSubmitting] = useState(false);

  useEffect(() => {
    // Both calls were previously unguarded .then()s: a network failure here left an unhandled
    // promise rejection and a permanently empty member/place list with no explanation to the user
    // (found during the Part-1 coding-principles audit, 2026-09-08) — now surfaced through the
    // same `error`/`ErrorText` slot the submit handler already uses.
    tripApi
      .listTripMembers(tripId)
      .then((m) => {
        setMembers(m);
        if (m.length > 0) setPaidBy(m[0].userId);
        setParticipants(new Set(m.map((x) => x.userId)));
      })
      .catch((e) => setError(extractErrorMessage(e, "Không thể tải danh sách thành viên")));
    placeApi
      .listPlaces(tripId)
      .then(setPlaces)
      .catch((e) => setError(extractErrorMessage(e, "Không thể tải danh sách địa điểm")));
  }, [tripId]);

  function toggleParticipant(userId: number) {
    setParticipants((prev) => {
      const next = new Set(prev);
      if (next.has(userId)) next.delete(userId);
      else next.add(userId);
      return next;
    });
  }

  async function handleSubmit() {
    setError(null);
    if (!title || amount === undefined || paidBy === undefined) {
      setError("Vui lòng nhập đủ tên khoản chi, số tiền và người trả");
      return;
    }

    let splits: ExpenseSplit[] | undefined;
    let participantUserIds: number[] | undefined;
    if (splitType === "CUSTOM") {
      splits = Object.entries(customSplits)
        .filter(([, amt]) => amt !== undefined && amt > 0)
        .map(([userId, amt]) => ({ userId: Number(userId), amount: amt as number }));
      if (splits.length === 0) {
        setError("Vui lòng nhập số tiền chia cho ít nhất 1 người");
        return;
      }
    } else {
      participantUserIds = participants.size > 0 ? Array.from(participants) : undefined;
    }

    let resolvedPlaceId: number | undefined;
    let newPlace: { name: string; note?: string; googleMapsUrl: string } | undefined;
    if (attachPlace) {
      if (placeMode === "EXISTING") {
        resolvedPlaceId = placeId;
      } else {
        newPlace = { name: newPlaceName, note: newPlaceNote || undefined, googleMapsUrl: newPlaceUrl };
      }
    }

    setSubmitting(true);
    try {
      await expenseApi.createExpense(tripId, {
        title,
        amount,
        currency,
        category,
        paidBy,
        splits,
        participantUserIds,
        spentAt: spentAt[0],
        placeId: resolvedPlaceId,
        newPlace,
      });
      navigation.goBack();
    } catch (e) {
      setError(extractErrorMessage(e, "Không thể thêm khoản chi"));
    } finally {
      setSubmitting(false);
    }
  }

  const paidByName = members.find((m) => m.userId === paidBy)?.displayName ?? "Chọn người trả";
  const placeName = places.find((p) => p.id === placeId)?.name ?? "Chọn địa điểm";

  return (
    <ScrollView contentContainerStyle={styles.container}>
      <TextInput mode="outlined" label="Tên khoản chi" value={title} onChangeText={setTitle} style={styles.input} />

      <View style={styles.row}>
        <CurrencyInput value={amount} onChange={setAmount} label="Số tiền" />
      </View>
      <Menu
        visible={currencyMenuOpen}
        onDismiss={() => setCurrencyMenuOpen(false)}
        anchor={
          <Button mode="outlined" onPress={() => setCurrencyMenuOpen(true)} style={styles.input}>
            Tiền tệ: {currency}
          </Button>
        }
      >
        {CURRENCIES.map((c) => (
          <Menu.Item
            key={c}
            title={c}
            onPress={() => {
              setCurrency(c);
              setCurrencyMenuOpen(false);
            }}
          />
        ))}
      </Menu>

      <Menu
        visible={categoryMenuOpen}
        onDismiss={() => setCategoryMenuOpen(false)}
        anchor={
          <Button mode="outlined" onPress={() => setCategoryMenuOpen(true)} style={styles.input}>
            Phân loại: {category ? categoryLabel(category) : "Tự động gợi ý"}
          </Button>
        }
      >
        <Menu.Item
          title="Tự động gợi ý"
          onPress={() => {
            setCategory(undefined);
            setCategoryMenuOpen(false);
          }}
        />
        {EXPENSE_CATEGORIES.map((c) => (
          <Menu.Item
            key={c.value}
            title={c.label}
            onPress={() => {
              setCategory(c.value);
              setCategoryMenuOpen(false);
            }}
          />
        ))}
      </Menu>

      <Menu
        visible={paidByMenuOpen}
        onDismiss={() => setPaidByMenuOpen(false)}
        anchor={
          <Button mode="outlined" onPress={() => setPaidByMenuOpen(true)} style={styles.input}>
            Người trả: {paidByName}
          </Button>
        }
      >
        {members.map((m) => (
          <Menu.Item
            key={m.userId}
            title={m.displayName}
            onPress={() => {
              setPaidBy(m.userId);
              setPaidByMenuOpen(false);
            }}
          />
        ))}
      </Menu>

      <Text variant="bodyMedium" style={styles.label}>
        Thời điểm chi (để trống = hiện tại)
      </Text>
      <DateRangePicker value={[spentAt[0], spentAt[0]]} onChange={(v) => setSpentAt([v[0], v[0]])} showTime />

      <Text variant="bodyMedium" style={styles.label}>
        Cách chia tiền
      </Text>
      <SegmentedButtons
        value={splitType}
        onValueChange={(v) => setSplitType(v as "EQUAL" | "CUSTOM")}
        buttons={[
          { value: "EQUAL", label: "Chia đều" },
          { value: "CUSTOM", label: "Chia tùy chỉnh" },
        ]}
        style={styles.input}
      />

      {splitType === "EQUAL" ? (
        members.map((m) => (
          <Checkbox.Item
            key={m.userId}
            label={m.displayName}
            status={participants.has(m.userId) ? "checked" : "unchecked"}
            onPress={() => toggleParticipant(m.userId)}
          />
        ))
      ) : (
        <View>
          <MutedText style={styles.muted}>
            Nhập số tiền từng người phải trả (tổng phải khớp số tiền khoản chi):
          </MutedText>
          {members.map((m) => (
            <View key={m.userId} style={styles.input}>
              <CurrencyInput
                label={m.displayName}
                value={customSplits[m.userId]}
                onChange={(v) => setCustomSplits((prev) => ({ ...prev, [m.userId]: v }))}
              />
            </View>
          ))}
        </View>
      )}

      <View style={styles.switchRow}>
        <Text variant="bodyMedium">Gắn địa điểm</Text>
        <Switch value={attachPlace} onValueChange={setAttachPlace} />
      </View>

      {attachPlace && (
        <>
          <SegmentedButtons
            value={placeMode}
            onValueChange={(v) => setPlaceMode(v as "EXISTING" | "NEW")}
            buttons={[
              { value: "EXISTING", label: "Có sẵn" },
              { value: "NEW", label: "Tạo mới" },
            ]}
            style={styles.input}
          />
          {placeMode === "EXISTING" ? (
            <Menu
              visible={placeMenuOpen}
              onDismiss={() => setPlaceMenuOpen(false)}
              anchor={
                <Button mode="outlined" onPress={() => setPlaceMenuOpen(true)} style={styles.input}>
                  {placeName}
                </Button>
              }
            >
              {places.map((p) => (
                <Menu.Item
                  key={p.id}
                  title={p.name}
                  onPress={() => {
                    setPlaceId(p.id);
                    setPlaceMenuOpen(false);
                  }}
                />
              ))}
            </Menu>
          ) : (
            <>
              <TextInput mode="outlined" label="Tên địa điểm" value={newPlaceName} onChangeText={setNewPlaceName} style={styles.input} />
              <TextInput mode="outlined" label="URL Google Maps" value={newPlaceUrl} onChangeText={setNewPlaceUrl} style={styles.input} />
              <TextInput mode="outlined" label="Ghi chú (tùy chọn)" value={newPlaceNote} onChangeText={setNewPlaceNote} style={styles.input} />
            </>
          )}
        </>
      )}

      <ErrorText>{error}</ErrorText>

      <Button mode="contained" onPress={handleSubmit} loading={submitting} style={styles.submit}>
        Thêm khoản chi
      </Button>
    </ScrollView>
  );
}

const styles = StyleSheet.create({
  container: { padding: 16 },
  input: { marginBottom: 12 },
  row: { marginBottom: 12 },
  label: { marginTop: 4, marginBottom: 8 },
  muted: { marginBottom: 8 },
  switchRow: { flexDirection: "row", justifyContent: "space-between", alignItems: "center", marginVertical: 12 },
  submit: { marginTop: 8, marginBottom: 32 },
});
