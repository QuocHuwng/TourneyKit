import axios from "axios";
import { useCallback, useEffect, useState } from "react";
import { AlertCircle, AlertTriangle, Loader2, RefreshCw, Trophy } from "lucide-react";
import {
  getTournamentRegistrationConfigApi,
  type TournamentEventConfig,
} from "@/features/registration/registrationConfigApi";
import {
  getTournamentStandingsApi,
  type TournamentStandingsResponse,
} from "@/features/standing/standingsApi";
import type { Tournament } from "@/types/common";

interface StandingsManagementTabProps {
  tournament: Tournament;
}

const TIE_BREAKER_LABELS: Record<string, string> = {
  POINTS: "Điểm",
  GOAL_DIFF: "Hiệu số",
  POINT_DIFF: "Hiệu số",
  GOALS_FOR: "Bàn/Điểm ghi",
  POINTS_FOR: "Điểm ghi",
  GOALS_AGAINST: "Bàn thua ít hơn",
  WINS: "Số trận thắng",
  HEAD_TO_HEAD: "Đối đầu trực tiếp",
};

function extractApiError(err: unknown, fallback: string): string {
  if (axios.isAxiosError(err)) {
    const msg = (err.response?.data as { message?: string } | undefined)?.message;
    if (msg) return msg;
  }
  return fallback;
}

export function StandingsManagementTab({ tournament }: StandingsManagementTabProps) {
  const [events, setEvents] = useState<TournamentEventConfig[]>([]);
  const [selectedEventId, setSelectedEventId] = useState<number | null>(null);
  const [selectedGroupId, setSelectedGroupId] = useState<number | null>(null);
  const [eventsLoaded, setEventsLoaded] = useState(false);

  const [standings, setStandings] = useState<TournamentStandingsResponse | null>(null);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState<string | null>(null);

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

  const loadStandings = useCallback(async () => {
    if (!eventsLoaded) return;
    setLoading(true);
    setError(null);
    try {
      const data = await getTournamentStandingsApi(tournament.id, {
        eventId: selectedEventId,
        groupId: selectedGroupId,
      });
      setStandings(data);
    } catch (err) {
      setError(extractApiError(err, "Không thể tải bảng xếp hạng từ máy chủ."));
    } finally {
      setLoading(false);
    }
  }, [eventsLoaded, selectedEventId, selectedGroupId, tournament.id]);

  useEffect(() => {
    loadStandings();
  }, [loadStandings]);

  const handleEventChange = (nextEventId: number | null) => {
    setSelectedEventId(nextEventId);
    setSelectedGroupId(null);
  };

  const rule = standings?.rankingRule;
  const groups = standings?.groups ?? [];

  return (
    <div className="space-y-6">
      {/* Toolbar + Ranking rules */}
      <div className="flex flex-col justify-between gap-4 rounded-2xl border border-white/[.07] bg-[#091a21] p-5 lg:flex-row lg:items-center">
        <div className="flex flex-wrap items-center gap-3">
          {events.length > 0 && (
            <select
              value={selectedEventId ?? ""}
              onChange={(e) => handleEventChange(e.target.value ? Number(e.target.value) : null)}
              className="rounded-xl border border-white/10 bg-[#041015] px-3.5 py-2 text-xs font-semibold text-white outline-none focus:border-cyan-400/50"
            >
              {events.map((ev) => (
                <option key={ev.id} value={ev.id}>
                  {ev.name} ({ev.participationType})
                </option>
              ))}
            </select>
          )}

          {groups.length > 1 && (
            <select
              value={selectedGroupId ?? ""}
              onChange={(e) => setSelectedGroupId(e.target.value ? Number(e.target.value) : null)}
              className="rounded-xl border border-white/10 bg-[#041015] px-3.5 py-2 text-xs font-semibold text-white outline-none focus:border-cyan-400/50"
            >
              <option value="">Tất cả bảng đấu ({groups.length})</option>
              {groups
                .filter((g) => g.groupId != null)
                .map((g) => (
                  <option key={g.groupId} value={g.groupId ?? ""}>
                    {g.groupName}
                  </option>
                ))}
            </select>
          )}

          <button
            type="button"
            onClick={loadStandings}
            disabled={loading}
            className="inline-flex items-center gap-1.5 rounded-xl border border-white/10 bg-white/[.03] px-3.5 py-2 text-xs font-semibold text-slate-300 hover:border-cyan-400/40 hover:text-white"
          >
            <RefreshCw className={`size-3.5 ${loading ? "animate-spin" : ""}`} /> Làm mới
          </button>
        </div>

        {rule && (
          <div className="flex flex-wrap items-center gap-2 text-xs text-slate-300">
            <span>
              <b className="text-white">Điểm:</b> Thắng {rule.pointsWin} · Hòa {rule.pointsDraw} · Thua{" "}
              {rule.pointsLoss}
            </span>
            <span className="hidden text-slate-600 sm:inline">|</span>
            <div className="flex flex-wrap items-center gap-1">
              {rule.tieBreakerOrder.map((tb, idx) => (
                <span
                  key={tb}
                  className="rounded-md border border-white/10 bg-white/[.04] px-2 py-0.5 text-[10px] font-semibold text-cyan-300"
                >
                  {idx + 1}. {TIE_BREAKER_LABELS[tb] ?? tb}
                </span>
              ))}
            </div>
          </div>
        )}
      </div>

      {error && (
        <div className="flex items-start gap-2.5 rounded-xl border border-rose-500/30 bg-rose-500/10 px-4 py-3 text-xs text-rose-200">
          <AlertCircle className="mt-0.5 size-4 shrink-0 text-rose-400" />
          <span>{error}</span>
        </div>
      )}

      {loading ? (
        <div className="flex min-h-[220px] items-center justify-center gap-2 rounded-2xl border border-white/[.07] bg-[#091a21] text-sm text-slate-400">
          <Loader2 className="size-5 animate-spin text-cyan-400" /> Đang tính bảng xếp hạng...
        </div>
      ) : groups.length === 0 ? (
        <div className="flex flex-col items-center justify-center rounded-2xl border border-white/[.07] bg-[#091a21] p-12 text-center">
          <Trophy className="mb-3 size-9 text-slate-600" />
          <h3 className="text-sm font-bold text-white">Chưa có bảng xếp hạng vòng bảng</h3>
          <p className="mt-1 max-w-md text-xs text-slate-400">
            Bảng xếp hạng tự động cập nhật cho các thể thức Vòng tròn hoặc Chia bảng ngay khi Ban tổ chức bốc thăm và xác nhận kết quả trận đấu.
          </p>
        </div>
      ) : (
        <div className="grid gap-6 xl:grid-cols-2">
          {groups.map((grp) => {
            const hasTie = grp.rows.some((r) => r.tiedWithPrevious);
            return (
              <div
                key={grp.groupId ?? grp.groupName}
                className="overflow-hidden rounded-2xl border border-white/[.07] bg-[#091a21]"
              >
                <div className="flex items-center justify-between border-b border-white/[.06] px-5 py-3.5">
                  <h3 className="text-sm font-extrabold text-white">{grp.groupName}</h3>
                  {hasTie && (
                    <span className="inline-flex items-center gap-1 rounded-full bg-amber-500/15 px-2.5 py-0.5 text-[10px] font-bold text-amber-300">
                      <AlertTriangle className="size-3" /> Có đội đồng chỉ số
                    </span>
                  )}
                </div>

                <div className="overflow-x-auto">
                  <div className="min-w-[460px]">
                    <div className="grid grid-cols-[36px_1fr_repeat(8,38px)] border-b border-white/[.06] px-4 py-3 text-center text-[10px] font-bold uppercase text-slate-500">
                      <span>#</span>
                      <span className="text-left">Đội</span>
                      <span>Tr</span>
                      <span>Th</span>
                      <span>H</span>
                      <span>B</span>
                      <span>BT</span>
                      <span>BB</span>
                      <span>HS</span>
                      <span>Đ</span>
                    </div>

                    {grp.rows.length === 0 ? (
                      <div className="px-4 py-6 text-center text-xs text-slate-500">
                        Chưa có đội trong bảng này.
                      </div>
                    ) : (
                      grp.rows.map((r) => (
                        <div
                          key={r.teamId}
                          className="grid grid-cols-[36px_1fr_repeat(8,38px)] items-center border-b border-white/[.05] px-4 py-3 text-center text-xs last:border-0"
                        >
                          <b className={r.rank <= 2 ? "text-cyan-400" : "text-slate-500"}>
                            {r.rank}
                          </b>
                          <div className="flex items-center gap-2 truncate text-left">
                            <b className="truncate text-white">{r.teamName}</b>
                            {r.tiedWithPrevious && (
                              <span className="shrink-0 rounded bg-amber-400/15 px-1.5 py-0.5 text-[9px] font-bold text-amber-300">
                                Đồng hạng
                              </span>
                            )}
                          </div>
                          <span className="text-slate-400">{r.played}</span>
                          <span className="text-emerald-300">{r.won}</span>
                          <span className="text-slate-400">{r.drawn}</span>
                          <span className="text-rose-300/80">{r.lost}</span>
                          <span className="text-slate-400">{r.goalsFor}</span>
                          <span className="text-slate-400">{r.goalsAgainst}</span>
                          <span className="text-slate-300">
                            {r.goalDiff > 0 ? `+${r.goalDiff}` : r.goalDiff}
                          </span>
                          <b className="text-white">{r.points}</b>
                        </div>
                      ))
                    )}
                  </div>
                </div>
              </div>
            );
          })}
        </div>
      )}
    </div>
  );
}
