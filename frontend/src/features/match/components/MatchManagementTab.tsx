import axios from "axios";
import { useCallback, useEffect, useMemo, useState } from "react";
import {
  AlertCircle,
  CheckCircle2,
  Clock,
  Edit3,
  Loader2,
  MapPin,
  Plus,
  RefreshCw,
  ShieldCheck,
  Trash2,
  Trophy,
  X,
} from "lucide-react";
import { BracketTree } from "@/features/match/components/BracketTree";
import {
  confirmMatchResultApi,
  listMatchesWithResultsApi,
  type MatchWithResultDto,
  type SetScoreDto,
  submitMatchResultApi,
  updateDraftMatchResultApi,
} from "@/features/match/matchResultApi";
import {
  getTournamentRegistrationConfigApi,
  type TournamentEventConfig,
} from "@/features/registration/registrationConfigApi";
import type { Tournament } from "@/types/common";

interface MatchManagementTabProps {
  tournament: Tournament;
}

function extractApiError(err: unknown, fallback: string): string {
  if (axios.isAxiosError(err)) {
    const status = err.response?.status;
    const msg = (err.response?.data as { message?: string } | undefined)?.message;
    if (msg) return status ? `[HTTP ${status}] ${msg}` : msg;
    if (status === 403) return "Bạn không có quyền nhập hoặc xác nhận kết quả giải đấu này (403).";
    if (status === 409) return "Xung đột trạng thái kết quả hoặc nhánh đấu (409).";
  }
  return fallback;
}

function resultBadge(resultStatus: string, bye: boolean) {
  if (bye) return { cls: "border-amber-400/25 bg-amber-500/10 text-amber-300", label: "BYE" };
  switch (resultStatus?.toUpperCase()) {
    case "CONFIRMED":
      return {
        cls: "border-emerald-400/30 bg-emerald-500/15 text-emerald-300",
        label: "Đã xác nhận",
      };
    case "DRAFT":
      return {
        cls: "border-amber-400/30 bg-amber-500/15 text-amber-300",
        label: "Nháp · Chờ xác nhận",
      };
    default:
      return {
        cls: "border-white/10 bg-white/5 text-slate-400",
        label: "Chưa có kết quả",
      };
  }
}

export function MatchManagementTab({ tournament }: MatchManagementTabProps) {
  const [events, setEvents] = useState<TournamentEventConfig[]>([]);
  const [selectedEventId, setSelectedEventId] = useState<number | null>(null);
  const [eventsLoaded, setEventsLoaded] = useState(false);

  const [matches, setMatches] = useState<MatchWithResultDto[]>([]);
  const [stageFilter, setStageFilter] = useState<"ALL" | "GROUP" | "KNOCKOUT">("ALL");
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState<string | null>(null);
  const [successMsg, setSuccessMsg] = useState<string | null>(null);
  const [confirmingId, setConfirmingId] = useState<number | null>(null);

  // Result modal state
  const [editing, setEditing] = useState<MatchWithResultDto | null>(null);
  const [scoreA, setScoreA] = useState("0");
  const [scoreB, setScoreB] = useState("0");
  const [penaltyA, setPenaltyA] = useState("");
  const [penaltyB, setPenaltyB] = useState("");
  const [outcomeType, setOutcomeType] = useState("NORMAL");
  const [note, setNote] = useState("");
  const [setScores, setSetScores] = useState<SetScoreDto[]>([]);
  const [saving, setSaving] = useState(false);
  const [modalError, setModalError] = useState<string | null>(null);

  useEffect(() => {
    let active = true;
    setEventsLoaded(false);
    getTournamentRegistrationConfigApi(tournament.id)
      .then((cfg) => {
        if (!active) return;
        setEvents(cfg.events);
        setSelectedEventId(cfg.events.length > 0 ? cfg.events[0].id : null);
      })
      .catch(() => {
        if (!active) return;
        setEvents([]);
        setSelectedEventId(null);
      })
      .finally(() => {
        if (active) setEventsLoaded(true);
      });
    return () => {
      active = false;
    };
  }, [tournament.id]);

  const loadMatches = useCallback(async () => {
    if (!eventsLoaded) return;
    setLoading(true);
    setError(null);
    try {
      const list = await listMatchesWithResultsApi(tournament.id, selectedEventId);
      setMatches(list);
    } catch (err) {
      setError(extractApiError(err, "Không thể tải danh sách trận đấu."));
    } finally {
      setLoading(false);
    }
  }, [eventsLoaded, selectedEventId, tournament.id]);

  useEffect(() => {
    loadMatches();
  }, [loadMatches]);

  const filteredMatches = useMemo(() => {
    if (stageFilter === "ALL") return matches;
    if (stageFilter === "KNOCKOUT") return matches.filter((m) => m.stageType === "KNOCKOUT");
    return matches.filter((m) => m.stageType !== "KNOCKOUT");
  }, [matches, stageFilter]);

  const openResultModal = (m: MatchWithResultDto) => {
    if (m.bye || m.resultStatus === "CONFIRMED" || m.teamAId == null || m.teamBId == null) return;
    setEditing(m);
    setModalError(null);
    setScoreA(String(m.scoreA ?? 0));
    setScoreB(String(m.scoreB ?? 0));
    setPenaltyA(m.penaltyScoreA != null ? String(m.penaltyScoreA) : "");
    setPenaltyB(m.penaltyScoreB != null ? String(m.penaltyScoreB) : "");
    setOutcomeType(m.outcomeType ?? "NORMAL");
    setNote(m.note ?? "");
    setSetScores(m.setScores ?? []);
  };

  const closeModal = () => {
    if (saving) return;
    setEditing(null);
    setModalError(null);
  };

  const addSetRow = () => {
    setSetScores((prev) => [...prev, { setNumber: prev.length + 1, scoreA: 0, scoreB: 0 }]);
  };

  const updateSetRow = (idx: number, field: "scoreA" | "scoreB", val: number) => {
    setSetScores((prev) =>
      prev.map((s, i) => (i === idx ? { ...s, [field]: Math.max(0, val) } : s))
    );
  };

  const removeSetRow = (idx: number) => {
    setSetScores((prev) =>
      prev.filter((_, i) => i !== idx).map((s, i) => ({ ...s, setNumber: i + 1 }))
    );
  };

  const buildPayload = () => {
    const numA = Number(scoreA);
    const numB = Number(scoreB);
    const hasPen = penaltyA.trim() !== "" || penaltyB.trim() !== "";
    return {
      scoreA: Number.isNaN(numA) ? 0 : numA,
      scoreB: Number.isNaN(numB) ? 0 : numB,
      penaltyScoreA: hasPen && penaltyA.trim() !== "" ? Number(penaltyA) : null,
      penaltyScoreB: hasPen && penaltyB.trim() !== "" ? Number(penaltyB) : null,
      setScores: setScores.length > 0 ? setScores : null,
      outcomeType,
      note: note.trim() || null,
    };
  };

  const handleSaveDraft = async (andConfirm: boolean) => {
    if (!editing) return;
    setModalError(null);
    setSaving(true);
    try {
      const payload = buildPayload();
      if (editing.resultStatus === "DRAFT") {
        await updateDraftMatchResultApi(tournament.id, editing.matchId, payload);
      } else {
        await submitMatchResultApi(tournament.id, editing.matchId, payload);
      }

      if (andConfirm) {
        const confirmed = await confirmMatchResultApi(tournament.id, editing.matchId);
        const advText = confirmed.advancedToMatchCode
          ? ` Đội thắng đã vào ${confirmed.advancedToMatchCode} (${confirmed.advancedSlot}).`
          : "";
        setSuccessMsg(`Đã xác nhận kết quả trận ${editing.matchCode}.${advText}`);
      } else {
        setSuccessMsg(
          `Đã lưu kết quả nháp trận ${editing.matchCode}. Bấm "Xác nhận" để cập nhật nhánh đấu và BXH.`
        );
      }
      setEditing(null);
      await loadMatches();
    } catch (err) {
      setModalError(extractApiError(err, "Không thể lưu kết quả trận đấu."));
    } finally {
      setSaving(false);
    }
  };

  const handleConfirmDirectly = async (m: MatchWithResultDto) => {
    setError(null);
    setSuccessMsg(null);
    setConfirmingId(m.matchId);
    try {
      const confirmed = await confirmMatchResultApi(tournament.id, m.matchId);
      const advText = confirmed.advancedToMatchCode
        ? ` Đội thắng đã vào ${confirmed.advancedToMatchCode} (${confirmed.advancedSlot}).`
        : "";
      setSuccessMsg(`Đã xác nhận kết quả chính thức trận ${m.matchCode}.${advText}`);
      await loadMatches();
    } catch (err) {
      setError(extractApiError(err, "Không thể xác nhận kết quả."));
    } finally {
      setConfirmingId(null);
    }
  };

  const confirmedCount = matches.filter((m) => m.resultStatus === "CONFIRMED").length;
  const draftCount = matches.filter((m) => m.resultStatus === "DRAFT").length;

  return (
    <div className="space-y-6">
      {/* Toolbar */}
      <div className="flex flex-col justify-between gap-4 rounded-2xl border border-white/[.075] bg-[#091a21] p-5 lg:flex-row lg:items-center">
        <div className="flex flex-wrap items-center gap-3">
          {events.length > 0 && (
            <select
              value={selectedEventId ?? ""}
              onChange={(e) => setSelectedEventId(e.target.value ? Number(e.target.value) : null)}
              className="rounded-xl border border-white/10 bg-[#041015] px-3.5 py-2 text-xs font-semibold text-white outline-none focus:border-cyan-400/50"
            >
              {events.map((ev) => (
                <option key={ev.id} value={ev.id}>
                  {ev.name} ({ev.participationType})
                </option>
              ))}
            </select>
          )}
          <div className="inline-flex rounded-xl border border-white/10 bg-[#041015] p-1 text-xs">
            {(
              [
                ["ALL", "Tất cả"],
                ["GROUP", "Vòng bảng"],
                ["KNOCKOUT", "Knock-out"],
              ] as const
            ).map(([val, label]) => (
              <button
                key={val}
                type="button"
                onClick={() => setStageFilter(val)}
                className={`rounded-lg px-3 py-1.5 font-semibold transition ${
                  stageFilter === val ? "bg-cyan-600 text-white" : "text-slate-400 hover:text-white"
                }`}
              >
                {label}
              </button>
            ))}
          </div>
        </div>

        <div className="flex flex-wrap items-center gap-3 text-xs text-slate-400">
          <span>
            Đã xác nhận: <b className="text-emerald-400">{confirmedCount}</b>/{matches.length}
          </span>
          {draftCount > 0 && (
            <span>
              Chờ xác nhận: <b className="text-amber-300">{draftCount}</b>
            </span>
          )}
          <button
            type="button"
            onClick={loadMatches}
            disabled={loading}
            className="inline-flex items-center gap-1.5 rounded-xl border border-white/10 bg-white/[.03] px-3.5 py-2 text-xs font-semibold text-slate-300 hover:border-cyan-400/40 hover:text-white"
          >
            <RefreshCw className={`size-3.5 ${loading ? "animate-spin" : ""}`} /> Làm mới
          </button>
        </div>
      </div>

      {error && (
        <div className="flex items-start gap-2.5 rounded-xl border border-rose-500/30 bg-rose-500/10 px-4 py-3 text-xs text-rose-200">
          <AlertCircle className="mt-0.5 size-4 shrink-0 text-rose-400" />
          <span>{error}</span>
        </div>
      )}

      {successMsg && (
        <div className="flex items-start gap-2.5 rounded-xl border border-emerald-400/25 bg-emerald-500/10 px-4 py-3 text-xs text-emerald-200">
          <CheckCircle2 className="mt-0.5 size-4 shrink-0 text-emerald-400" />
          <span>{successMsg}</span>
        </div>
      )}

      {loading ? (
        <div className="flex min-h-[220px] items-center justify-center gap-2 rounded-2xl border border-white/[.075] bg-[#091a21] text-sm text-slate-400">
          <Loader2 className="size-5 animate-spin text-cyan-400" /> Đang tải danh sách trận đấu...
        </div>
      ) : matches.length === 0 ? (
        <div className="rounded-2xl border border-white/[.075] bg-[#091a21] p-12 text-center text-xs text-slate-400">
          Chưa có trận đấu nào. Vui lòng bốc thăm và sinh trận đấu ở tab <b className="text-cyan-300">Bốc thăm hạt giống</b> trước.
        </div>
      ) : (
        <>
          {/* Match List */}
          <section className="space-y-3">
            <h3 className="text-sm font-bold text-white">
              Danh sách trận đấu & Quản lý kết quả ({filteredMatches.length})
            </h3>
            {filteredMatches.map((m) => {
              const badge = resultBadge(m.resultStatus, m.bye);
              const canEdit = !m.bye && m.resultStatus !== "CONFIRMED" && m.teamAId != null && m.teamBId != null;
              const canConfirm = !m.bye && m.resultStatus === "DRAFT";

              return (
                <div
                  key={m.matchId}
                  className="flex flex-col justify-between gap-4 rounded-2xl border border-white/[.07] bg-[#091a21] p-4 lg:flex-row lg:items-center"
                >
                  <div className="flex flex-wrap items-center gap-4">
                    <div className="w-24 shrink-0">
                      <span className="block text-xs font-extrabold text-cyan-400">{m.matchCode}</span>
                      <span className="text-[10px] text-slate-500">
                        {m.groupName || m.stageName || `Vòng ${m.roundNumber}`}
                      </span>
                    </div>

                    <div>
                      <div className="flex flex-wrap items-center gap-2 text-sm font-bold text-white">
                        <span className={m.winnerTeamId && m.winnerTeamId === m.teamAId ? "text-emerald-300" : ""}>
                          {m.teamAName}
                        </span>
                        <span className="rounded-md bg-white/[.07] px-2.5 py-0.5 text-cyan-300">
                          {m.scoreA != null ? m.scoreA : "-"} : {m.scoreB != null ? m.scoreB : "-"}
                          {m.penaltyScoreA != null && m.penaltyScoreB != null
                            ? ` (Pen ${m.penaltyScoreA}-${m.penaltyScoreB})`
                            : ""}
                        </span>
                        <span className={m.winnerTeamId && m.winnerTeamId === m.teamBId ? "text-emerald-300" : ""}>
                          {m.teamBName}
                        </span>
                      </div>

                      <div className="mt-1 flex flex-wrap items-center gap-3 text-[11px] text-slate-400">
                        {m.scheduledDate && (
                          <span className="inline-flex items-center gap-1">
                            <Clock className="size-3 text-cyan-400/70" />
                            {m.scheduledDate} {m.scheduledStartTime?.slice(0, 5)}
                          </span>
                        )}
                        {m.venueName && (
                          <span className="inline-flex items-center gap-1">
                            <MapPin className="size-3 text-cyan-400/70" />
                            {m.venueName}
                          </span>
                        )}
                        {m.setScores.length > 0 && (
                          <span className="text-slate-300">
                            Sets: {m.setScores.map((s) => `${s.scoreA}-${s.scoreB}`).join(", ")}
                          </span>
                        )}
                        {m.winnerTeamName && m.resultStatus === "CONFIRMED" && (
                          <span className="inline-flex items-center gap-1 text-emerald-300">
                            <Trophy className="size-3 text-amber-400" /> Thắng: {m.winnerTeamName}
                          </span>
                        )}
                        {m.note && <span className="italic text-slate-400">· {m.note}</span>}
                      </div>
                    </div>
                  </div>

                  <div className="flex flex-wrap items-center gap-2.5">
                    <span className={`rounded-full border px-2.5 py-1 text-[10px] font-bold ${badge.cls}`}>
                      {badge.label}
                    </span>

                    {canEdit && (
                      <button
                        type="button"
                        onClick={() => openResultModal(m)}
                        className="inline-flex items-center gap-1.5 rounded-lg border border-white/10 bg-white/[.04] px-3 py-1.5 text-xs font-semibold text-slate-200 hover:border-cyan-400/40"
                      >
                        <Edit3 className="size-3.5" />
                        {m.resultStatus === "DRAFT" ? "Sửa nháp" : "Nhập kết quả"}
                      </button>
                    )}

                    {canConfirm && (
                      <button
                        type="button"
                        onClick={() => handleConfirmDirectly(m)}
                        disabled={confirmingId === m.matchId}
                        className="inline-flex items-center gap-1.5 rounded-lg bg-emerald-600 px-3 py-1.5 text-xs font-bold text-white hover:bg-emerald-500 disabled:opacity-50"
                      >
                        {confirmingId === m.matchId ? (
                          <Loader2 className="size-3.5 animate-spin" />
                        ) : (
                          <ShieldCheck className="size-3.5" />
                        )}
                        Xác nhận
                      </button>
                    )}
                  </div>
                </div>
              );
            })}
          </section>

          {/* Real Knockout Bracket */}
          <section className="space-y-3">
            <h3 className="text-sm font-bold text-white">Sơ đồ nhánh đấu Knock-out</h3>
            <BracketTree matches={matches} onSelectMatch={openResultModal} />
          </section>
        </>
      )}

      {/* Result Input / Edit Modal */}
      {editing && (
        <div className="fixed inset-0 z-50 flex items-center justify-center bg-black/70 p-4 backdrop-blur-sm">
          <div className="max-h-[90vh] w-full max-w-lg overflow-y-auto rounded-2xl border border-white/10 bg-[#081920] p-6 shadow-2xl">
            <div className="mb-4 flex items-start justify-between gap-3">
              <div>
                <p className="text-[10px] font-bold uppercase tracking-widest text-cyan-400">
                  {editing.resultStatus === "DRAFT" ? "Cập nhật kết quả nháp" : "Nhập kết quả trận đấu"} ·{" "}
                  {editing.matchCode}
                </p>
                <h3 className="mt-1 text-base font-bold text-white">
                  {editing.teamAName} vs {editing.teamBName}
                </h3>
              </div>
              <button
                type="button"
                onClick={closeModal}
                className="rounded-lg p-1.5 text-slate-400 hover:bg-white/10 hover:text-white"
              >
                <X className="size-4" />
              </button>
            </div>

            {modalError && (
              <div className="mb-4 flex items-start gap-2 rounded-xl border border-rose-500/35 bg-rose-500/10 p-3 text-xs text-rose-200">
                <AlertCircle className="mt-0.5 size-4 shrink-0 text-rose-400" />
                <span>{modalError}</span>
              </div>
            )}

            <div className="space-y-4">
              {/* Main scores */}
              <div className="grid grid-cols-2 gap-4">
                <label className="text-xs font-semibold text-slate-300">
                  {editing.teamAName}
                  <input
                    type="number"
                    min={0}
                    value={scoreA}
                    onChange={(e) => setScoreA(e.target.value)}
                    className="mt-1.5 h-11 w-full rounded-xl border border-white/10 bg-[#041015] px-3 text-center text-base font-bold text-white outline-none focus:border-cyan-400/50"
                  />
                </label>
                <label className="text-xs font-semibold text-slate-300">
                  {editing.teamBName}
                  <input
                    type="number"
                    min={0}
                    value={scoreB}
                    onChange={(e) => setScoreB(e.target.value)}
                    className="mt-1.5 h-11 w-full rounded-xl border border-white/10 bg-[#041015] px-3 text-center text-base font-bold text-white outline-none focus:border-cyan-400/50"
                  />
                </label>
              </div>

              {/* Outcome Type */}
              <label className="block text-xs font-semibold text-slate-300">
                Loại kết quả
                <select
                  value={outcomeType}
                  onChange={(e) => setOutcomeType(e.target.value)}
                  className="mt-1.5 h-10 w-full rounded-xl border border-white/10 bg-[#041015] px-3 text-xs text-white outline-none focus:border-cyan-400/50"
                >
                  <option value="NORMAL">Thi đấu bình thường (NORMAL)</option>
                  <option value="WALKOVER_A">{editing.teamAName} thắng xử thắng / đối thủ bỏ cuộc</option>
                  <option value="WALKOVER_B">{editing.teamBName} thắng xử thắng / đối thủ bỏ cuộc</option>
                </select>
              </label>

              {/* Optional Penalty scores */}
              <div className="grid grid-cols-2 gap-4">
                <label className="text-xs text-slate-400">
                  Penalty / Tie-break ({editing.teamAName})
                  <input
                    type="number"
                    min={0}
                    placeholder="Bỏ trống nếu không có"
                    value={penaltyA}
                    onChange={(e) => setPenaltyA(e.target.value)}
                    className="mt-1 h-10 w-full rounded-xl border border-white/10 bg-[#041015] px-3 text-xs text-white outline-none focus:border-cyan-400/50"
                  />
                </label>
                <label className="text-xs text-slate-400">
                  Penalty / Tie-break ({editing.teamBName})
                  <input
                    type="number"
                    min={0}
                    placeholder="Bỏ trống nếu không có"
                    value={penaltyB}
                    onChange={(e) => setPenaltyB(e.target.value)}
                    className="mt-1 h-10 w-full rounded-xl border border-white/10 bg-[#041015] px-3 text-xs text-white outline-none focus:border-cyan-400/50"
                  />
                </label>
              </div>

              {/* Optional per-set scores */}
              <div className="rounded-xl border border-white/[.08] bg-[#041015]/70 p-3.5">
                <div className="mb-2 flex items-center justify-between">
                  <span className="text-xs font-semibold text-slate-300">
                    Điểm từng set / hiệp (tùy chọn)
                  </span>
                  <button
                    type="button"
                    onClick={addSetRow}
                    className="inline-flex items-center gap-1 rounded-lg border border-cyan-500/30 bg-cyan-500/10 px-2.5 py-1 text-[11px] font-semibold text-cyan-300 hover:bg-cyan-500/20"
                  >
                    <Plus className="size-3" /> Thêm set
                  </button>
                </div>
                {setScores.length === 0 ? (
                  <p className="text-[11px] text-slate-500">
                    Dùng cho các môn tính set như Cầu lông, Bóng chuyền, Pickleball...
                  </p>
                ) : (
                  <div className="space-y-2">
                    {setScores.map((s, idx) => (
                      <div key={s.setNumber} className="flex items-center gap-2 text-xs">
                        <span className="w-12 text-slate-400">Set {s.setNumber}</span>
                        <input
                          type="number"
                          min={0}
                          value={s.scoreA}
                          onChange={(e) => updateSetRow(idx, "scoreA", Number(e.target.value))}
                          className="h-8 w-20 rounded-lg border border-white/10 bg-[#091a21] px-2 text-center text-white"
                        />
                        <span className="text-slate-500">-</span>
                        <input
                          type="number"
                          min={0}
                          value={s.scoreB}
                          onChange={(e) => updateSetRow(idx, "scoreB", Number(e.target.value))}
                          className="h-8 w-20 rounded-lg border border-white/10 bg-[#091a21] px-2 text-center text-white"
                        />
                        <button
                          type="button"
                          onClick={() => removeSetRow(idx)}
                          className="ml-auto rounded p-1 text-slate-500 hover:text-rose-400"
                        >
                          <Trash2 className="size-3.5" />
                        </button>
                      </div>
                    ))}
                  </div>
                )}
              </div>

              {/* Note */}
              <label className="block text-xs text-slate-400">
                Ghi chú
                <input
                  value={note}
                  onChange={(e) => setNote(e.target.value)}
                  maxLength={300}
                  placeholder="VD: Thắng hiệp phụ, bỏ cuộc vì chấn thương..."
                  className="mt-1 h-10 w-full rounded-xl border border-white/10 bg-[#041015] px-3 text-xs text-white outline-none focus:border-cyan-400/50"
                />
              </label>

              {/* Actions */}
              <div className="flex flex-wrap items-center justify-end gap-2 pt-2">
                <button
                  type="button"
                  onClick={closeModal}
                  disabled={saving}
                  className="rounded-xl border border-white/10 px-4 py-2 text-xs text-slate-300 hover:bg-white/5"
                >
                  Hủy
                </button>
                <button
                  type="button"
                  onClick={() => handleSaveDraft(false)}
                  disabled={saving}
                  className="rounded-xl border border-cyan-500/40 bg-cyan-500/15 px-4 py-2 text-xs font-bold text-cyan-200 hover:bg-cyan-500/25 disabled:opacity-50"
                >
                  {saving ? "Đang lưu..." : "Lưu nháp"}
                </button>
                <button
                  type="button"
                  onClick={() => handleSaveDraft(true)}
                  disabled={saving}
                  className="inline-flex items-center gap-1.5 rounded-xl bg-emerald-600 px-4 py-2 text-xs font-bold text-white hover:bg-emerald-500 disabled:opacity-50"
                >
                  <ShieldCheck className="size-3.5" /> Lưu & Xác nhận chính thức
                </button>
              </div>
            </div>
          </div>
        </div>
      )}
    </div>
  );
}
