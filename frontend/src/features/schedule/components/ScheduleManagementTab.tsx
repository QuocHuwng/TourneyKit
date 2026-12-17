import axios from "axios";
import { Fragment, useCallback, useEffect, useMemo, useState } from "react";
import {
  AlertCircle,
  AlertTriangle,
  Calendar,
  CheckCircle2,
  ChevronLeft,
  ChevronRight,
  Clock,
  Edit3,
  Loader2,
  MapPin,
  RefreshCw,
  Sparkles,
  X,
} from "lucide-react";
import {
  type ConflictSuggestionDto,
  type ExplainConflictsResponse,
  explainScheduleConflictsApi,
} from "@/features/ai/aiApi";
import {
  getTournamentRegistrationConfigApi,
  type TournamentEventConfig,
} from "@/features/registration/registrationConfigApi";
import {
  type AutoScheduleResponse,
  autoScheduleApi,
  getTournamentScheduleApi,
  manualUpdateScheduleApi,
  type ScheduleConflictDto,
  type ScheduledMatchDto,
  type TournamentScheduleResponse,
} from "@/features/schedule/scheduleApi";
import type { Tournament } from "@/types/common";

interface ScheduleManagementTabProps {
  tournament: Tournament;
}

const WEEKDAY_VI = ["Chủ Nhật", "Thứ Hai", "Thứ Ba", "Thứ Tư", "Thứ Năm", "Thứ Sáu", "Thứ Bảy"];

function formatDateVi(isoDate: string): string {
  const parts = isoDate.split("-").map(Number);
  if (parts.length !== 3) return isoDate;
  const d = new Date(parts[0], parts[1] - 1, parts[2]);
  const wd = WEEKDAY_VI[d.getDay()] ?? "";
  const dd = String(parts[2]).padStart(2, "0");
  const mm = String(parts[1]).padStart(2, "0");
  return `${wd}, ${dd}/${mm}/${parts[0]}`;
}

function formatTimeShort(t: string | null): string {
  if (!t) return "--:--";
  return t.slice(0, 5);
}

function addMinutesToTime(hhmm: string, minutes: number): string {
  const [h, m] = hhmm.split(":").map(Number);
  if (Number.isNaN(h) || Number.isNaN(m)) return hhmm;
  const total = h * 60 + m + minutes;
  if (total >= 24 * 60) return "23:59";
  const nh = Math.floor(total / 60);
  const nm = total % 60;
  return `${String(nh).padStart(2, "0")}:${String(nm).padStart(2, "0")}`;
}

function extractApiError(err: unknown, fallback: string): string {
  if (axios.isAxiosError(err)) {
    const status = err.response?.status;
    const msg = (err.response?.data as { message?: string } | undefined)?.message;
    if (msg) return status ? `[HTTP ${status}] ${msg}` : msg;
    if (status === 403) return "Bạn không có quyền chỉnh sửa lịch của giải đấu này (403).";
    if (status === 404) return "Không tìm thấy giải đấu, nội dung hoặc trận đấu (404).";
    if (status === 409) return "Xung đột lịch thi đấu (409). Vui lòng chọn sân hoặc khung giờ khác.";
  }
  return fallback;
}

function statusBadge(status: string) {
  switch (status?.toUpperCase()) {
    case "COMPLETED":
      return "border-emerald-400/30 bg-emerald-500/15 text-emerald-300";
    case "IN_PROGRESS":
      return "border-amber-400/30 bg-amber-500/15 text-amber-300";
    case "SCHEDULED":
      return "border-cyan-400/30 bg-cyan-500/15 text-cyan-300";
    default:
      return "border-white/10 bg-white/5 text-slate-400";
  }
}

function statusLabel(status: string) {
  switch (status?.toUpperCase()) {
    case "COMPLETED":
      return "Đã hoàn thành";
    case "IN_PROGRESS":
      return "Đang đấu";
    case "SCHEDULED":
      return "Đã xếp lịch";
    default:
      return "Chưa xếp lịch";
  }
}

export function ScheduleManagementTab({ tournament }: ScheduleManagementTabProps) {
  const [events, setEvents] = useState<TournamentEventConfig[]>([]);
  const [selectedEventId, setSelectedEventId] = useState<number | null>(null);
  const [eventsLoaded, setEventsLoaded] = useState(false);

  const [schedule, setSchedule] = useState<TournamentScheduleResponse | null>(null);
  const [selectedDate, setSelectedDate] = useState<string | null>(null);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState<string | null>(null);
  const [successMsg, setSuccessMsg] = useState<string | null>(null);

  const [autoRunning, setAutoRunning] = useState(false);
  const [overwriteScheduled, setOverwriteScheduled] = useState(false);
  const [lastAutoResult, setLastAutoResult] = useState<AutoScheduleResponse | null>(null);
  const [conflicts, setConflicts] = useState<ScheduleConflictDto[]>([]);
  const [aiExplaining, setAiExplaining] = useState(false);
  const [aiExplainResult, setAiExplainResult] = useState<ExplainConflictsResponse | null>(null);
  const [aiExplainError, setAiExplainError] = useState<string | null>(null);
  const [aiRateLimited, setAiRateLimited] = useState(false);

  // Manual schedule modal state
  const [editingMatch, setEditingMatch] = useState<ScheduledMatchDto | null>(null);
  const [editVenueId, setEditVenueId] = useState<string>("");
  const [editDate, setEditDate] = useState<string>("");
  const [editStartTime, setEditStartTime] = useState<string>("08:00");
  const [editEndTime, setEditEndTime] = useState<string>("");
  const [editSaving, setEditSaving] = useState(false);
  const [editError, setEditError] = useState<string | null>(null);

  // 1. Load events of tournament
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

  // 2. Load schedule from real Backend API
  const loadSchedule = useCallback(async () => {
    if (!eventsLoaded) return;
    setLoading(true);
    setError(null);
    try {
      const data = await getTournamentScheduleApi(tournament.id, {
        eventId: selectedEventId,
      });
      setSchedule(data);
      setSelectedDate((prev) => {
        if (prev && data.dates.includes(prev)) return prev;
        if (data.scheduledMatches.length > 0 && data.scheduledMatches[0].scheduledDate) {
          return data.scheduledMatches[0].scheduledDate;
        }
        return data.dates[0] ?? null;
      });
    } catch (err) {
      setError(extractApiError(err, "Không thể tải lịch thi đấu từ máy chủ."));
    } finally {
      setLoading(false);
    }
  }, [eventsLoaded, selectedEventId, tournament.id]);

  useEffect(() => {
    loadSchedule();
  }, [loadSchedule]);

  // Clear auto-run conflict banner when switching event
  useEffect(() => {
    setLastAutoResult(null);
    setConflicts([]);
    setAiExplainResult(null);
    setAiExplainError(null);
    setAiRateLimited(false);
    setSuccessMsg(null);
  }, [selectedEventId]);

  const handleExplainConflictsWithAi = async () => {
    setAiExplaining(true);
    setAiExplainError(null);
    setAiRateLimited(false);
    try {
      const res = await explainScheduleConflictsApi(tournament.id, {
        eventId: selectedEventId,
        conflicts: conflicts.map((c) => ({
          matchId: c.matchId,
          matchCode: c.matchCode,
          reasonCode: c.reasonCode,
          detail: c.detail,
        })),
      });
      setAiExplainResult(res);
    } catch (err) {
      if (axios.isAxiosError(err) && err.response?.status === 429) {
        setAiRateLimited(true);
      }
      setAiExplainError(extractApiError(err, "Không thể phân tích xung đột bằng AI."));
    } finally {
      setAiExplaining(false);
    }
  };

  const applySuggestionToModal = (sg: ConflictSuggestionDto) => {
    const match =
      schedule?.unscheduledMatches.find((m) => m.matchId === sg.matchId) ??
      schedule?.scheduledMatches.find((m) => m.matchId === sg.matchId);
    if (!match) return;
    setEditingMatch(match);
    setEditError(null);
    setEditVenueId(String(sg.venueId));
    setEditDate(sg.scheduledDate);
    setEditStartTime(formatTimeShort(sg.scheduledStartTime));
    setEditEndTime(formatTimeShort(sg.scheduledEndTime));
  };

  const handleAutoSchedule = async () => {
    setAutoRunning(true);
    setError(null);
    setSuccessMsg(null);
    try {
      const res = await autoScheduleApi(tournament.id, {
        eventId: selectedEventId,
        overwriteScheduled,
      });
      setLastAutoResult(res);
      setConflicts(res.conflicts);
      if (res.fullyScheduled) {
        setSuccessMsg(
          `Đã tự động xếp ${res.scheduledCount} trận trong ${res.elapsedMs}ms (bảo toàn ${res.preservedCompletedCount} trận đã hoàn thành).`
        );
      } else {
        setSuccessMsg(
          `Đã xếp ${res.scheduledCount}/${res.totalTargetMatches} trận (${res.unscheduledCount} trận còn xung đột — xem chi tiết bên phải).`
        );
      }
      await loadSchedule();
    } catch (err) {
      setError(extractApiError(err, "Tự động xếp lịch thất bại."));
    } finally {
      setAutoRunning(false);
    }
  };

  const openManualModal = (match: ScheduledMatchDto) => {
    if (match.status?.toUpperCase() === "COMPLETED") return;
    setEditingMatch(match);
    setEditError(null);
    const defaultVenue =
      match.venueId != null
        ? String(match.venueId)
        : schedule?.venues[0]
          ? String(schedule.venues[0].id)
          : "";
    const defaultDate =
      match.scheduledDate ?? selectedDate ?? schedule?.dates[0] ?? new Date().toISOString().slice(0, 10);
    const defaultStart = match.scheduledStartTime
      ? formatTimeShort(match.scheduledStartTime)
      : formatTimeShort(schedule?.timeWindowStart ?? "08:00");
    const defaultEnd = match.scheduledEndTime
      ? formatTimeShort(match.scheduledEndTime)
      : addMinutesToTime(defaultStart, schedule?.matchDurationMinutes ?? tournament.matchDurationMinutes);

    setEditVenueId(defaultVenue);
    setEditDate(defaultDate);
    setEditStartTime(defaultStart);
    setEditEndTime(defaultEnd);
  };

  const closeManualModal = () => {
    if (editSaving) return;
    setEditingMatch(null);
    setEditError(null);
  };

  const handleSaveManualSchedule = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!editingMatch) return;
    setEditError(null);

    if (!editVenueId) {
      setEditError("Vui lòng chọn sân thi đấu.");
      return;
    }
    if (!editDate) {
      setEditError("Vui lòng chọn ngày thi đấu.");
      return;
    }
    if (!editStartTime) {
      setEditError("Vui lòng chọn giờ bắt đầu.");
      return;
    }
    if (editEndTime && editEndTime <= editStartTime) {
      setEditError("Giờ kết thúc phải sau giờ bắt đầu.");
      return;
    }

    setEditSaving(true);
    try {
      await manualUpdateScheduleApi(tournament.id, editingMatch.matchId, {
        venueId: Number(editVenueId),
        scheduledDate: editDate,
        scheduledStartTime: editStartTime,
        scheduledEndTime: editEndTime || null,
      });
      setEditingMatch(null);
      setSuccessMsg(`Đã cập nhật lịch trận ${editingMatch.matchCode} thành công.`);
      setConflicts((prev) => prev.filter((c) => c.matchCode !== editingMatch.matchCode));
      setSelectedDate(editDate);
      await loadSchedule();
    } catch (err) {
      // Never fake UI state on conflict (409) or validation error (400)
      setEditError(extractApiError(err, "Không thể cập nhật lịch thi đấu."));
    } finally {
      setEditSaving(false);
    }
  };

  // Filtered matches for currently selected date
  const matchesOnSelectedDate = useMemo(() => {
    if (!schedule) return [];
    if (!selectedDate) return schedule.scheduledMatches;
    return schedule.scheduledMatches.filter((m) => m.scheduledDate === selectedDate);
  }, [schedule, selectedDate]);

  // Build ordered unique start-time rows for the Date x Venue grid
  const timeRows = useMemo(() => {
    const times = new Set<string>();
    for (const m of matchesOnSelectedDate) {
      if (m.scheduledStartTime) {
        times.add(formatTimeShort(m.scheduledStartTime));
      }
    }
    if (times.size === 0 && schedule) {
      // Show standard time window slots as empty grid rows
      const start = formatTimeShort(schedule.timeWindowStart);
      const end = formatTimeShort(schedule.timeWindowEnd);
      const dur = Math.max(15, schedule.matchDurationMinutes || 45);
      let cursor = start;
      let guard = 0;
      while (guard < 16) {
        const next = addMinutesToTime(cursor, dur);
        if (next > end || next <= cursor) break;
        times.add(cursor);
        cursor = next;
        guard++;
      }
    }
    return Array.from(times).sort();
  }, [matchesOnSelectedDate, schedule]);

  const venues = schedule?.venues ?? [];
  const dates = schedule?.dates ?? [];
  const currentDateIdx = selectedDate ? dates.indexOf(selectedDate) : -1;

  const progressPct = useMemo(() => {
    if (!schedule || schedule.totalMatches === 0) return 0;
    return Math.round((schedule.scheduledCount / schedule.totalMatches) * 100);
  }, [schedule]);

  const activeEventName = useMemo(() => {
    if (!selectedEventId) return "Toàn giải";
    return events.find((e) => e.id === selectedEventId)?.name ?? `Nội dung #${selectedEventId}`;
  }, [events, selectedEventId]);

  return (
    <div className="space-y-5">
      {/* Top Bar: Event selector + Settings summary + Auto Schedule action */}
      <div className="flex flex-col justify-between gap-4 rounded-2xl border border-white/[.075] bg-[#091a21] p-5 lg:flex-row lg:items-center">
        <div className="space-y-2">
          <div className="flex flex-wrap items-center gap-3">
            <p className="text-[10px] font-bold uppercase tracking-[.16em] text-cyan-400">
              Xếp lịch thi đấu · {activeEventName}
            </p>
            {events.length > 0 && (
              <select
                value={selectedEventId ?? ""}
                onChange={(e) => setSelectedEventId(e.target.value ? Number(e.target.value) : null)}
                className="rounded-lg border border-white/10 bg-[#041015] px-3 py-1.5 text-xs font-semibold text-white outline-none focus:border-cyan-400/50"
              >
                {events.map((ev) => (
                  <option key={ev.id} value={ev.id}>
                    {ev.name} ({ev.participationType})
                  </option>
                ))}
              </select>
            )}
          </div>
          <p className="text-xs text-slate-400">
            {venues.length} sân hoạt động · Khung giờ{" "}
            {formatTimeShort(schedule?.timeWindowStart ?? "08:00")} –{" "}
            {formatTimeShort(schedule?.timeWindowEnd ?? "18:00")} · Thời lượng{" "}
            {schedule?.matchDurationMinutes ?? tournament.matchDurationMinutes} phút · Nghỉ tối thiểu{" "}
            {schedule?.minRestMinutes ?? tournament.minRestMinutes} phút · Tối đa{" "}
            {schedule?.maxMatchesPerDay ?? tournament.maxMatchesPerDay} trận/đội/ngày
          </p>
        </div>

        <div className="flex flex-wrap items-center gap-3">
          <label className="inline-flex cursor-pointer items-center gap-2 text-xs text-slate-300">
            <input
              type="checkbox"
              checked={overwriteScheduled}
              onChange={(e) => setOverwriteScheduled(e.target.checked)}
              className="size-3.5 rounded border-white/20 bg-[#041015] accent-cyan-500"
            />
            Xếp lại các trận chưa đấu
          </label>
          <button
            type="button"
            onClick={loadSchedule}
            disabled={loading}
            className="inline-flex items-center gap-1.5 rounded-xl border border-white/10 bg-white/[.03] px-3.5 py-2.5 text-xs font-semibold text-slate-300 hover:border-cyan-400/40 hover:text-white disabled:opacity-50"
          >
            <RefreshCw className={`size-3.5 ${loading ? "animate-spin" : ""}`} /> Làm mới
          </button>
          <button
            type="button"
            onClick={handleAutoSchedule}
            disabled={autoRunning || loading || tournament.isLocked}
            className="inline-flex items-center justify-center gap-2 rounded-xl bg-cyan-600 px-5 py-2.5 text-xs font-bold text-white shadow-[0_10px_30px_rgba(6,182,212,.25)] hover:bg-cyan-500 disabled:cursor-not-allowed disabled:opacity-50"
          >
            {autoRunning ? (
              <>
                <Loader2 className="size-4 animate-spin" /> Đang xếp lịch...
              </>
            ) : (
              <>
                <Sparkles className="size-4" /> Tự động xếp lịch
              </>
            )}
          </button>
        </div>
      </div>

      {/* Feedback alerts */}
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

      {/* Main Content */}
      {loading ? (
        <div className="flex min-h-[260px] items-center justify-center gap-2 rounded-2xl border border-white/[.075] bg-[#091a21] text-sm text-slate-400">
          <Loader2 className="size-5 animate-spin text-cyan-400" /> Đang tải lịch thi đấu...
        </div>
      ) : !schedule || schedule.totalMatches === 0 ? (
        <div className="flex flex-col items-center justify-center rounded-2xl border border-white/[.075] bg-[#091a21] px-6 py-14 text-center">
          <Calendar className="mb-3 size-10 text-slate-600" />
          <h3 className="text-base font-bold text-white">Chưa có trận đấu nào để xếp lịch</h3>
          <p className="mt-1.5 max-w-md text-xs text-slate-400">
            Vui lòng chuyển sang tab <b className="text-cyan-300">Bốc thăm hạt giống</b> để thực hiện bốc thăm và sinh danh sách trận đấu cho nội dung này trước.
          </p>
        </div>
      ) : (
        <div className="grid gap-5 xl:grid-cols-[1fr_360px]">
          {/* Left: Date x Venue Grid + Unscheduled Matches */}
          <div className="space-y-5">
            <div className="overflow-hidden rounded-2xl border border-white/[.075] bg-[#091a21]">
              {/* Date Navigation Header */}
              <div className="flex flex-wrap items-center justify-between gap-3 border-b border-white/[.07] px-5 py-4">
                <div className="flex items-center gap-2">
                  <button
                    type="button"
                    disabled={currentDateIdx <= 0}
                    onClick={() => currentDateIdx > 0 && setSelectedDate(dates[currentDateIdx - 1])}
                    className="rounded-lg border border-white/10 p-2 text-slate-400 hover:text-white disabled:opacity-30"
                    title="Ngày trước"
                  >
                    <ChevronLeft className="size-4" />
                  </button>
                  <select
                    value={selectedDate ?? ""}
                    onChange={(e) => setSelectedDate(e.target.value || null)}
                    className="rounded-lg border border-white/10 bg-[#041015] px-3 py-1.5 text-xs font-bold text-white outline-none focus:border-cyan-400/50"
                  >
                    {dates.length === 0 && <option value="">Chưa có ngày thi đấu</option>}
                    {dates.map((d) => (
                      <option key={d} value={d}>
                        {formatDateVi(d)}
                      </option>
                    ))}
                  </select>
                  <button
                    type="button"
                    disabled={currentDateIdx < 0 || currentDateIdx >= dates.length - 1}
                    onClick={() =>
                      currentDateIdx >= 0 &&
                      currentDateIdx < dates.length - 1 &&
                      setSelectedDate(dates[currentDateIdx + 1])
                    }
                    className="rounded-lg border border-white/10 p-2 text-slate-400 hover:text-white disabled:opacity-30"
                    title="Ngày sau"
                  >
                    <ChevronRight className="size-4" />
                  </button>
                </div>
                <div className="text-xs text-slate-400">
                  {matchesOnSelectedDate.length} trận trong ngày ·{" "}
                  <span className="font-semibold text-cyan-300">
                    {schedule.scheduledCount} / {schedule.totalMatches}
                  </span>{" "}
                  trận đã xếp
                </div>
              </div>

              {/* Date x Venue Matrix */}
              {venues.length === 0 ? (
                <div className="p-8 text-center text-xs text-amber-300">
                  Giải đấu chưa có sân thi đấu nào đang hoạt động.
                </div>
              ) : (
                <div className="overflow-x-auto">
                  <div
                    className="schedule-grid"
                    style={{
                      minWidth: `${92 + Math.max(1, venues.length) * 210}px`,
                      gridTemplateColumns: `92px repeat(${Math.max(1, venues.length)}, minmax(210px, 1fr))`,
                    }}
                  >
                    <div className="grid-head font-bold uppercase tracking-wider">Thời gian</div>
                    {venues.map((v) => (
                      <div className="grid-head" key={v.id}>
                        <span className="mb-1 flex items-center gap-1.5 text-xs font-bold text-slate-200">
                          <MapPin className="size-3 text-cyan-400" /> {v.name}
                        </span>
                        <span className="text-[10px] text-slate-500">
                          {v.locationNote || tournament.venue}
                        </span>
                      </div>
                    ))}

                    {timeRows.map((timeKey) => (
                      <Fragment key={timeKey}>
                        <div className="time-cell">
                          <span>{timeKey}</span>
                          <small>{schedule.matchDurationMinutes} phút</small>
                        </div>
                        {venues.map((v) => {
                          const cellMatches = matchesOnSelectedDate.filter(
                            (m) =>
                              m.venueId === v.id &&
                              formatTimeShort(m.scheduledStartTime) === timeKey
                          );
                          return (
                            <div className="slot-cell space-y-2" key={`${timeKey}-${v.id}`}>
                              {cellMatches.length > 0 ? (
                                cellMatches.map((match) => {
                                  const isCompleted = match.status?.toUpperCase() === "COMPLETED";
                                  const tone = isCompleted
                                    ? "emerald"
                                    : match.stageType === "KNOCKOUT"
                                      ? "amber"
                                      : "violet";
                                  return (
                                    <div
                                      key={match.matchId}
                                      className={`match-card ${tone} group relative`}
                                    >
                                      <div className="col-span-2 mb-1 flex items-center justify-between gap-1">
                                        <span className="text-[9px] font-extrabold uppercase tracking-wider text-slate-400">
                                          {match.groupName
                                            ? `${match.groupName} · `
                                            : match.stageName
                                              ? `${match.stageName} · `
                                              : ""}
                                          {match.matchCode}
                                        </span>
                                        <span
                                          className={`rounded border px-1.5 py-0.5 text-[9px] font-bold ${statusBadge(match.status)}`}
                                        >
                                          {statusLabel(match.status)}
                                        </span>
                                      </div>
                                      <strong className="truncate">{match.teamAName}</strong>
                                      <span className="vs">vs</span>
                                      <strong className="col-span-2 truncate">{match.teamBName}</strong>
                                      <div className="col-span-2 mt-1.5 flex items-center justify-between border-t border-white/[.06] pt-1.5 text-[10px] text-slate-400">
                                        <span className="inline-flex items-center gap-1">
                                          <Clock className="size-3 text-cyan-400/80" />
                                          {formatTimeShort(match.scheduledStartTime)}–
                                          {formatTimeShort(match.scheduledEndTime)}
                                        </span>
                                        {!isCompleted && !tournament.isLocked && (
                                          <button
                                            type="button"
                                            onClick={() => openManualModal(match)}
                                            className="inline-flex items-center gap-1 rounded px-1.5 py-0.5 text-[10px] font-semibold text-cyan-300 hover:bg-cyan-500/15"
                                          >
                                            <Edit3 className="size-3" /> Sửa
                                          </button>
                                        )}
                                      </div>
                                    </div>
                                  );
                                })
                              ) : (
                                <span className="text-[11px] text-slate-700">Trống</span>
                              )}
                            </div>
                          );
                        })}
                      </Fragment>
                    ))}
                  </div>
                </div>
              )}
            </div>

            {/* Unscheduled Matches List */}
            <div className="rounded-2xl border border-white/[.075] bg-[#091a21] p-5">
              <div className="mb-3 flex items-center justify-between">
                <h3 className="text-sm font-bold text-white">
                  Trận chưa xếp lịch ({schedule.unscheduledMatches.length})
                </h3>
                <span className="text-[11px] text-slate-400">
                  Bấm "Tự động xếp lịch" hoặc chọn xếp thủ công từng trận
                </span>
              </div>
              {schedule.unscheduledMatches.length === 0 ? (
                <div className="flex items-center gap-2 rounded-xl border border-emerald-400/20 bg-emerald-500/10 px-4 py-3 text-xs text-emerald-300">
                  <CheckCircle2 className="size-4 shrink-0" /> Tất cả các trận đấu của nội dung này đều đã được xếp lịch!
                </div>
              ) : (
                <div className="grid gap-2.5 sm:grid-cols-2 lg:grid-cols-3">
                  {schedule.unscheduledMatches.map((m) => (
                    <div
                      key={m.matchId}
                      className="flex flex-col justify-between gap-2 rounded-xl border border-white/[.08] bg-[#041015]/80 p-3.5"
                    >
                      <div>
                        <div className="mb-1 flex items-center justify-between text-[10px] font-bold uppercase tracking-wider text-slate-400">
                          <span>
                            {m.groupName ? `${m.groupName} · ` : ""}
                            {m.matchCode}
                          </span>
                          <span className="text-slate-500">Vòng {m.roundNumber}</span>
                        </div>
                        <p className="text-xs font-bold text-white">
                          {m.teamAName} <span className="font-normal text-slate-500">vs</span>{" "}
                          {m.teamBName}
                        </p>
                      </div>
                      {!tournament.isLocked && (
                        <button
                          type="button"
                          onClick={() => openManualModal(m)}
                          className="inline-flex items-center justify-center gap-1.5 rounded-lg border border-cyan-500/30 bg-cyan-500/10 px-3 py-1.5 text-[11px] font-semibold text-cyan-300 hover:bg-cyan-500/20"
                        >
                          <Edit3 className="size-3" /> Xếp lịch thủ công
                        </button>
                      )}
                    </div>
                  ))}
                </div>
              )}
            </div>
          </div>

          {/* Right Sidebar: Conflicts Diagnostics & Progress */}
          <aside className="space-y-4">
            <div className="overflow-hidden rounded-2xl border border-teal-400/20 bg-[#091a21]">
              <div className="border-b border-white/[.07] p-5">
                <div className="mb-2 flex items-center gap-3">
                  <span className="flex size-9 items-center justify-center rounded-xl bg-teal-500/20 text-teal-300">
                    <AlertTriangle className="size-5" />
                  </span>
                  <div>
                    <p className="text-[10px] font-bold uppercase tracking-[.12em] text-teal-300">
                      Constraint Schedule Solver
                    </p>
                    <h2 className="text-sm font-bold text-white">Chẩn đoán xung đột lịch</h2>
                  </div>
                </div>
                <p className="text-xs leading-5 text-slate-400">
                  {conflicts.length > 0
                    ? `${conflicts.length} trận chưa thể xếp tự động do không thỏa mãn 5 ràng buộc cứng.`
                    : lastAutoResult
                      ? `Lần chạy gần nhất xếp thành công ${lastAutoResult.scheduledCount}/${lastAutoResult.totalTargetMatches} trận trong ${lastAutoResult.elapsedMs}ms.`
                      : "Hệ thống kiểm tra đồng bộ 5 ràng buộc cứng: không trùng sân, không trùng đội, đủ giờ nghỉ, giới hạn trận/ngày và đúng khung giờ."}
                </p>

                {(conflicts.length > 0 || schedule.unscheduledMatches.length > 0) && (
                  <button
                    type="button"
                    onClick={handleExplainConflictsWithAi}
                    disabled={aiExplaining}
                    className="mt-3 inline-flex w-full items-center justify-center gap-2 rounded-xl border border-teal-400/35 bg-teal-500/15 px-3.5 py-2 text-xs font-bold text-teal-200 hover:bg-teal-500/25 disabled:opacity-50"
                  >
                    {aiExplaining ? (
                      <>
                        <Loader2 className="size-3.5 animate-spin" /> AI đang phân tích xung đột...
                      </>
                    ) : (
                      <>
                        <Sparkles className="size-3.5" /> AI giải thích & gợi ý xử lý (T17)
                      </>
                    )}
                  </button>
                )}
              </div>

              {aiExplainError && (
                <div
                  className={`mx-5 mt-4 flex items-start gap-2 rounded-xl border p-3 text-[11px] ${
                    aiRateLimited
                      ? "border-amber-400/35 bg-amber-500/10 text-amber-200"
                      : "border-rose-500/30 bg-rose-500/10 text-rose-200"
                  }`}
                >
                  <AlertCircle className="mt-0.5 size-4 shrink-0" />
                  <span>{aiExplainError}</span>
                </div>
              )}

              {aiExplainResult && (
                <div className="mx-5 mt-4 space-y-2.5 rounded-xl border border-teal-400/25 bg-teal-500/[.07] p-3.5">
                  <div className="flex items-center justify-between gap-2 text-[10px]">
                    <span className="font-bold uppercase tracking-wider text-teal-300">
                      Phân tích AI (chỉ gợi ý)
                    </span>
                    <span
                      className={`rounded px-1.5 py-0.5 font-semibold ${
                        aiExplainResult.providerMode === "OFFLINE_FALLBACK"
                          ? "bg-amber-500/20 text-amber-200"
                          : "bg-emerald-500/20 text-emerald-200"
                      }`}
                    >
                      {aiExplainResult.providerMode === "OFFLINE_FALLBACK"
                        ? "Offline Fallback"
                        : aiExplainResult.cacheHit
                          ? "Cache Hit"
                          : "Gemini AI"}
                    </span>
                  </div>
                  <p className="whitespace-pre-line text-[11px] leading-5 text-slate-200">
                    {aiExplainResult.explanation}
                  </p>
                  {aiExplainResult.verifiedSuggestions.length > 0 && (
                    <div className="space-y-1.5 pt-1">
                      <p className="text-[10px] font-bold uppercase tracking-wider text-slate-400">
                        Gợi ý đã kiểm chứng (bấm để mở form xác nhận)
                      </p>
                      {aiExplainResult.verifiedSuggestions.map((sg, idx) => (
                        <button
                          key={`${sg.matchCode}-${idx}`}
                          type="button"
                          disabled={tournament.isLocked}
                          onClick={() => applySuggestionToModal(sg)}
                          className="w-full rounded-lg border border-white/10 bg-[#041015]/80 p-2.5 text-left text-[11px] transition hover:border-teal-400/45 hover:bg-teal-500/10 disabled:opacity-40"
                        >
                          <b className="block text-white">{sg.title}</b>
                          <span className="text-slate-400">{sg.reason}</span>
                        </button>
                      ))}
                    </div>
                  )}
                </div>
              )}

              <div className="max-h-[420px] space-y-3 overflow-y-auto p-5">
                {conflicts.length > 0 ? (
                  conflicts.map((cf, idx) => {
                    const targetMatch = schedule.unscheduledMatches.find(
                      (m) => m.matchCode === cf.matchCode
                    );
                    return (
                      <div
                        key={`${cf.matchCode}-${idx}`}
                        className="rounded-xl border border-rose-500/25 bg-rose-500/[.06] p-3.5"
                      >
                        <div className="mb-1.5 flex items-center justify-between gap-2">
                          <span className="text-xs font-bold text-white">{cf.matchCode}</span>
                          <span className="rounded bg-rose-500/20 px-2 py-0.5 text-[9px] font-bold text-rose-300">
                            {cf.reasonCode}
                          </span>
                        </div>
                        <p className="mb-1 text-[11px] font-semibold text-slate-200">
                          {cf.teamAName} vs {cf.teamBName}
                        </p>
                        <p className="text-[11px] leading-5 text-slate-300">{cf.detail}</p>
                        {targetMatch && !tournament.isLocked && (
                          <button
                            type="button"
                            onClick={() => openManualModal(targetMatch)}
                            className="mt-2.5 inline-flex items-center gap-1 text-[11px] font-semibold text-cyan-300 hover:underline"
                          >
                            <Edit3 className="size-3" /> Chỉnh lịch thủ công trận này
                          </button>
                        )}
                      </div>
                    );
                  })
                ) : (
                  <div className="flex items-center gap-2 rounded-xl border border-emerald-400/20 bg-emerald-500/10 p-4 text-xs text-emerald-300">
                    <CheckCircle2 className="size-4 shrink-0" /> Không có xung đột lịch thi đấu.
                  </div>
                )}
              </div>
            </div>

            <div className="rounded-2xl border border-white/[.07] bg-[#091a21] p-5">
              <div className="mb-3 flex items-center justify-between">
                <span className="text-sm font-bold text-white">Tiến độ xếp lịch</span>
                <span className="text-xs font-bold text-cyan-400">{progressPct}%</span>
              </div>
              <div className="h-1.5 overflow-hidden rounded-full bg-white/[.06]">
                <div
                  className="h-full rounded-full bg-cyan-500 transition-all"
                  style={{ width: `${progressPct}%` }}
                />
              </div>
              <div className="mt-4 grid grid-cols-3 gap-2 text-center">
                <div>
                  <b className="block text-lg text-white">{schedule.scheduledCount}</b>
                  <span className="text-[10px] text-slate-500">Đã xếp</span>
                </div>
                <div>
                  <b className="block text-lg text-amber-300">{schedule.unscheduledCount}</b>
                  <span className="text-[10px] text-slate-500">Chưa xếp</span>
                </div>
                <div>
                  <b className="block text-lg text-emerald-400">{schedule.completedCount}</b>
                  <span className="text-[10px] text-slate-500">Hoàn thành</span>
                </div>
              </div>
            </div>
          </aside>
        </div>
      )}

      {/* Manual Schedule Edit Modal */}
      {editingMatch && (
        <div className="fixed inset-0 z-50 flex items-center justify-center bg-black/70 p-4 backdrop-blur-sm">
          <div className="w-full max-w-md rounded-2xl border border-white/10 bg-[#091a21] p-6 shadow-2xl">
            <div className="mb-4 flex items-start justify-between gap-3">
              <div>
                <p className="text-[10px] font-bold uppercase tracking-widest text-cyan-400">
                  Chỉnh lịch thủ công · {editingMatch.matchCode}
                </p>
                <h3 className="mt-1 text-base font-bold text-white">
                  {editingMatch.teamAName} vs {editingMatch.teamBName}
                </h3>
              </div>
              <button
                type="button"
                onClick={closeManualModal}
                className="rounded-lg p-1.5 text-slate-400 hover:bg-white/10 hover:text-white"
              >
                <X className="size-4" />
              </button>
            </div>

            {editError && (
              <div className="mb-4 flex items-start gap-2 rounded-xl border border-rose-500/35 bg-rose-500/10 p-3 text-xs text-rose-200">
                <AlertCircle className="mt-0.5 size-4 shrink-0 text-rose-400" />
                <span>{editError}</span>
              </div>
            )}

            <form onSubmit={handleSaveManualSchedule} className="space-y-4">
              <div>
                <label className="mb-1.5 block text-xs font-semibold text-slate-300">
                  Sân thi đấu *
                </label>
                <select
                  value={editVenueId}
                  onChange={(e) => setEditVenueId(e.target.value)}
                  required
                  className="w-full rounded-xl border border-white/10 bg-[#041015] px-3.5 py-2.5 text-xs text-white outline-none focus:border-cyan-400/50"
                >
                  <option value="">-- Chọn sân --</option>
                  {venues.map((v) => (
                    <option key={v.id} value={v.id}>
                      {v.name} {v.locationNote ? `(${v.locationNote})` : ""}
                    </option>
                  ))}
                </select>
              </div>

              <div>
                <label className="mb-1.5 block text-xs font-semibold text-slate-300">
                  Ngày thi đấu *
                </label>
                <input
                  type="date"
                  value={editDate}
                  onChange={(e) => setEditDate(e.target.value)}
                  required
                  className="w-full rounded-xl border border-white/10 bg-[#041015] px-3.5 py-2.5 text-xs text-white outline-none focus:border-cyan-400/50"
                />
              </div>

              <div className="grid grid-cols-2 gap-3">
                <div>
                  <label className="mb-1.5 block text-xs font-semibold text-slate-300">
                    Giờ bắt đầu *
                  </label>
                  <input
                    type="time"
                    value={editStartTime}
                    onChange={(e) => {
                      const val = e.target.value;
                      setEditStartTime(val);
                      if (val) {
                        setEditEndTime(
                          addMinutesToTime(
                            val,
                            schedule?.matchDurationMinutes ?? tournament.matchDurationMinutes
                          )
                        );
                      }
                    }}
                    required
                    className="w-full rounded-xl border border-white/10 bg-[#041015] px-3.5 py-2.5 text-xs text-white outline-none focus:border-cyan-400/50"
                  />
                </div>
                <div>
                  <label className="mb-1.5 block text-xs font-semibold text-slate-300">
                    Giờ kết thúc
                  </label>
                  <input
                    type="time"
                    value={editEndTime}
                    onChange={(e) => setEditEndTime(e.target.value)}
                    className="w-full rounded-xl border border-white/10 bg-[#041015] px-3.5 py-2.5 text-xs text-white outline-none focus:border-cyan-400/50"
                  />
                </div>
              </div>

              <p className="text-[11px] text-slate-400">
                Khung giờ cho phép:{" "}
                <b className="text-slate-200">
                  {formatTimeShort(schedule?.timeWindowStart ?? "08:00")} –{" "}
                  {formatTimeShort(schedule?.timeWindowEnd ?? "18:00")}
                </b>{" "}
                · Nghỉ tối thiểu{" "}
                <b className="text-slate-200">
                  {schedule?.minRestMinutes ?? tournament.minRestMinutes} phút
                </b>
              </p>

              <div className="flex items-center justify-end gap-2.5 pt-2">
                <button
                  type="button"
                  onClick={closeManualModal}
                  disabled={editSaving}
                  className="rounded-xl border border-white/10 px-4 py-2 text-xs font-semibold text-slate-300 hover:bg-white/5"
                >
                  Hủy
                </button>
                <button
                  type="submit"
                  disabled={editSaving}
                  className="inline-flex items-center gap-2 rounded-xl bg-cyan-600 px-5 py-2 text-xs font-bold text-white hover:bg-cyan-500 disabled:opacity-50"
                >
                  {editSaving ? (
                    <>
                      <Loader2 className="size-3.5 animate-spin" /> Đang lưu...
                    </>
                  ) : (
                    "Lưu lịch thi đấu"
                  )}
                </button>
              </div>
            </form>
          </div>
        </div>
      )}
    </div>
  );
}
