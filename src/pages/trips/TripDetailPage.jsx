import { useCallback, useEffect, useRef, useState } from "react";
import { Button, Card, Tabs, Tag, Typography, message } from "antd";
import { DownloadOutlined } from "@ant-design/icons";
import { useParams } from "react-router-dom";
import * as tripApi from "../../api/tripApi";
import * as placeApi from "../../api/placeApi";
import { useExpenses } from "../../hooks/useExpenses";
import LoadingSpinner from "../../components/common/LoadingSpinner";
import { formatDate } from "../../utils/dateFormatter";
import { extractErrorMessage } from "../../utils/errorMessage";
import TripMemberPicker from "./components/TripMemberPicker";
import ExpenseForm from "./components/ExpenseForm";
import ExpenseList from "./components/ExpenseList";
import ExpenseFilterBar from "./components/ExpenseFilterBar";
import SettlementSummary from "./components/SettlementSummary";
import PlaceForm from "./components/PlaceForm";
import PlaceList from "./components/PlaceList";
import PlaceFilterBar from "./components/PlaceFilterBar";
import TripNoteForm from "./components/TripNoteForm";
import TripNoteList from "./components/TripNoteList";

/**
 * The trip detail screen — route `/trips/:tripId`. Renders the trip header (name, dates,
 * default currency) and a `Tabs` with one tab per sub-flow: Thành viên (`TripMemberPicker`),
 * Chi tiêu (`ExpenseForm` + `ExpenseFilterBar` + `ExpenseList` + Excel export), Địa điểm
 * (`PlaceForm` + `PlaceFilterBar` + `PlaceList`), Ghi chú (`TripNoteForm` + `TripNoteList`), and
 * Công nợ (`SettlementSummary`).
 *
 * Side effects: fetches trip + members + places + settlement + notes in parallel on mount (and
 * whenever `tripId` changes, i.e. navigating between trips), and independently reloads places
 * when the place date-range filter changes.
 *
 * Cleanup: `isMountedRef` guards every state update made from these async loads — it flips to
 * `false` in a dedicated unmount effect's cleanup, and each load function checks it before
 * calling its setter. Without this, navigating away from a trip while its initial fetch is still
 * in flight (or switching `tripId` quickly) could apply a stale response's data to a page that's
 * already showing something else, or update state after unmount — see
 * feedback_coding_principles.md.
 */
export default function TripDetailPage() {
  const { tripId } = useParams();
  const [trip, setTrip] = useState(null);
  const [members, setMembers] = useState([]);
  const [places, setPlaces] = useState([]);
  const [notes, setNotes] = useState([]);
  const [settlement, setSettlement] = useState(null);
  const [loading, setLoading] = useState(true);
  const [exporting, setExporting] = useState(false);

  const [expenseCategory, setExpenseCategory] = useState(undefined);
  const [expenseDateRange, setExpenseDateRange] = useState([undefined, undefined]);
  const [placeDateRange, setPlaceDateRange] = useState([undefined, undefined]);

  const { expenses, reload: reloadExpenses } = useExpenses(tripId, {
    category: expenseCategory,
    dateRange: expenseDateRange,
  });

  const isMountedRef = useRef(true);
  useEffect(
    () => () => {
      isMountedRef.current = false;
    },
    []
  );

  const loadMembers = useCallback(async () => {
    const data = await tripApi.listTripMembers(tripId);
    if (isMountedRef.current) setMembers(data);
  }, [tripId]);

  const loadPlaces = useCallback(async () => {
    const data = await placeApi.listPlaces(tripId, { fromDate: placeDateRange[0], toDate: placeDateRange[1] });
    if (isMountedRef.current) setPlaces(data);
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [tripId, placeDateRange[0], placeDateRange[1]]);

  const loadSettlement = useCallback(async () => {
    const data = await tripApi.getSettlement(tripId);
    if (isMountedRef.current) setSettlement(data);
  }, [tripId]);

  const loadNotes = useCallback(async () => {
    const data = await tripApi.listTripNotes(tripId);
    if (isMountedRef.current) setNotes(data);
  }, [tripId]);

  useEffect(() => {
    async function loadAll() {
      setLoading(true);
      try {
        const [tripData] = await Promise.all([
          tripApi.getTrip(tripId),
          loadMembers(),
          loadPlaces(),
          loadSettlement(),
          loadNotes(),
        ]);
        if (isMountedRef.current) setTrip(tripData);
      } catch (error) {
        if (isMountedRef.current) {
          message.error(extractErrorMessage(error, "Không thể tải thông tin chuyến đi"));
        }
      } finally {
        if (isMountedRef.current) setLoading(false);
      }
    }
    loadAll();
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [tripId]);

  useEffect(() => {
    if (!loading) loadPlaces();
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [placeDateRange[0], placeDateRange[1]]);

  if (loading || !trip) return <LoadingSpinner />;

  // A new expense can change the settlement (new debt) and, if it attached a new place, the
  // place list too — so all three are refreshed together instead of just the expense list.
  async function handleExpenseCreated() {
    await Promise.all([reloadExpenses(), loadPlaces(), loadSettlement()]);
  }

  async function handleDeleteNote(noteId) {
    try {
      await tripApi.deleteTripNote(tripId, noteId);
      message.info("Đã xóa ghi chú");
      loadNotes();
    } catch (error) {
      message.error(extractErrorMessage(error, "Không thể xóa ghi chú"));
    }
  }

  // Downloads the exported .xlsx as a Blob and triggers a browser download via a throwaway
  // <a download> element (no server-hosted download URL exists) — the object URL is revoked
  // right after the click so it doesn't linger and hold the Blob in memory.
  async function handleExportExcel() {
    setExporting(true);
    try {
      const { blob, filename } = await tripApi.exportExpensesExcel(tripId);
      const url = window.URL.createObjectURL(blob);
      const link = document.createElement("a");
      link.href = url;
      link.download = filename;
      document.body.appendChild(link);
      link.click();
      link.remove();
      window.URL.revokeObjectURL(url);
    } catch (error) {
      message.error(error.message || "Không thể xuất file Excel");
    } finally {
      setExporting(false);
    }
  }

  const tabItems = [
    {
      key: "members",
      label: `Thành viên (${members.length})`,
      children: <TripMemberPicker tripId={tripId} members={members} onMemberAdded={loadMembers} />,
    },
    {
      key: "expenses",
      label: `Chi tiêu (${expenses.length})`,
      children: (
        <>
          <ExpenseForm
            tripId={tripId}
            members={members}
            places={places}
            defaultCurrency={trip.defaultCurrency}
            onCreated={handleExpenseCreated}
          />
          <ExpenseFilterBar
            category={expenseCategory}
            onCategoryChange={setExpenseCategory}
            dateRange={expenseDateRange}
            onDateRangeChange={setExpenseDateRange}
          />
          <Button icon={<DownloadOutlined />} onClick={handleExportExcel} loading={exporting} style={{ marginBottom: 16 }}>
            Xuất Excel
          </Button>
          <ExpenseList expenses={expenses} members={members} places={places} />
        </>
      ),
    },
    {
      key: "places",
      label: `Địa điểm (${places.length})`,
      children: (
        <>
          <PlaceForm tripId={tripId} onCreated={loadPlaces} />
          <PlaceFilterBar dateRange={placeDateRange} onDateRangeChange={setPlaceDateRange} />
          <PlaceList places={places} />
        </>
      ),
    },
    {
      key: "notes",
      label: `Ghi chú (${notes.length})`,
      children: (
        <>
          <TripNoteForm tripId={tripId} onCreated={loadNotes} />
          <TripNoteList notes={notes} members={members} onDelete={handleDeleteNote} />
        </>
      ),
    },
    {
      key: "settlement",
      label: "Công nợ",
      children: <SettlementSummary tripId={tripId} settlement={settlement} onUpdated={setSettlement} />,
    },
  ];

  return (
    <Card
      title={
        <>
          {trip.name} <Tag>{trip.defaultCurrency}</Tag>
        </>
      }
    >
      <Typography.Paragraph type="secondary">
        {formatDate(trip.startDate)} - {formatDate(trip.endDate)}
      </Typography.Paragraph>
      <Tabs items={tabItems} />
    </Card>
  );
}
