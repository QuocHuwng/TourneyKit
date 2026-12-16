import axios from "axios";
import { useEffect, useMemo, useState } from "react";
import {
  AlertCircle,
  CheckCircle2,
  GitBranch,
  History,
  Loader2,
  Play,
  RotateCcw,
  Shield,
  Shuffle,
  Sparkles,
  Users,
} from "lucide-react";
import {
  type BackendMatchDto,
  type DrawFormat,
  type DrawGroupDto,
  type DrawHistoryItem,
  type DrawRevealStepDto,
  type DrawTeamDto,
  executeDrawApi,
  getDrawCandidatesApi,
  getDrawHistoryApi,
  listTournamentMatchesApi,
} from "@/features/draw/drawApi";
import {
  getTournamentRegistrationConfigApi,
  type TournamentEventConfig,
} from "@/features/registration/registrationConfigApi";
import type { Tournament } from "@/types/common";

interface DrawManagementTabProps {
  tournament: Tournament;
}

const FORMAT_LABELS: Record<DrawFormat, string> = {
  ROUND_ROBIN: "Vòng tròn tính điểm",
  KNOCKOUT: "Loại trực tiếp (Knock-out)",
  GROUP_KNOCKOUT: "Chia bảng + Knock-out",
};

export function DrawManagementTab({ tournament }: DrawManagementTabProps) {
  const [events, setEvents] = useState<TournamentEventConfig[]>([]);
  const [selectedEventId, setSelectedEventId] = useState<number | null>(null);
  const [eventsLoaded, setEventsLoaded] = useState(false);

  const [candidates, setCandidates] = useState<DrawTeamDto[]>([]);
  const [history, setHistory] = useState<DrawHistoryItem[]>([]);
  const [matches, setMatches] = useState<BackendMatchDto[]>([]);
  const [loading, setLoading] = useState(true);
  const [executing, setExecuting] = useState(false);

  const [drawFormat, setDrawFormat] = useState<DrawFormat>(tournament.format || "GROUP_KNOCKOUT");
  const [groupCount, setGroupCount] = useState(2);
  const [qualifiersPerGroup, setQualifiersPerGroup] = useState(2);
  const [randomSeed, setRandomSeed] = useState("");
  const [note, setNote] = useState("");
  const [teamSeeds, setTeamSeeds] = useState<Record<number, string>>({});

  const [activeGroups, setActiveGroups] = useState<DrawGroupDto[]>([]);
  const [revealSteps, setRevealSteps] = useState<DrawRevealStepDto[]>([]);
  const [revealedCount, setRevealedCount] = useState(0);
  const [activeSeed, setActiveSeed] = useState<string | null>(null);

  const [error, setError] = useState<string | null>(null);
  const [successMsg, setSuccessMsg] = useState<string | null>(null);

  // 1. Load tournament events first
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

  // 2. Load candidates, draw history, and matches for selectedEventId
  const loadEventDrawState = async (evId: number | null) => {
    setLoading(true);
    setError(null);
    try {
      const [candList, histList, matchList] = await Promise.all([
        getDrawCandidatesApi(tournament.id, evId),
        getDrawHistoryApi(tournament.id, evId),
        listTournamentMatchesApi(tournament.id, { eventId: evId }),
      ]);
      setCandidates(candList);
      setHistory(histList);
      setMatches(matchList);

      const initialSeeds: Record<number, string> = {};
      candList.forEach((c) => {
        if (c.seedNumber !== null) initialSeeds[c.teamId] = String(c.seedNumber);
      });
      setTeamSeeds(initialSeeds);

      if (histList.length > 0) {
        const latest = histList[0];
        setActiveSeed(latest.randomSeed);
        const snapGroups = (latest.resultSnapshot?.groups as DrawGroupDto[] | undefined) || [];
        const snapSteps = (latest.resultSnapshot?.revealSteps as DrawRevealStepDto[] | undefined) || [];
        setActiveGroups(snapGroups);
        setRevealSteps(snapSteps);
        setRevealedCount(snapSteps.length);
      } else {
        setActiveSeed(null);
        setActiveGroups([]);
        setRevealSteps([]);
        setRevealedCount(0);
      }
    } catch (err) {
      setError(
        axios.isAxiosError(err)
          ? (err.response?.data as { message?: string } | undefined)?.message ||
              "Không thể tải dữ liệu bốc thăm của giải đấu."
          : "Không thể tải dữ liệu bốc thăm của giải đấu."
      );
    } finally {
      setLoading(false);
    }
  };

  useEffect(() => {
    if (!eventsLoaded) return;
    void loadEventDrawState(selectedEventId);
  }, [tournament.id, selectedEventId, eventsLoaded]);

  const handleExecuteDraw = async (e: React.FormEvent) => {
    e.preventDefault();
    setExecuting(true);
    setError(null);
    setSuccessMsg(null);
    try {
      const parsedSeeds: Record<number, number> = {};
      for (const [tid, raw] of Object.entries(teamSeeds)) {
        if (raw.trim() !== "") {
          parsedSeeds[Number(tid)] = Number(raw);
        }
      }

      const res = await executeDrawApi(tournament.id, {
        eventId: selectedEventId,
        drawFormat,
        groupCount: drawFormat === "GROUP_KNOCKOUT" ? groupCount : 1,
        qualifiersPerGroup: drawFormat === "GROUP_KNOCKOUT" ? qualifiersPerGroup : undefined,
        randomSeed: randomSeed.trim() || undefined,
        teamSeeds: Object.keys(parsedSeeds).length > 0 ? parsedSeeds : undefined,
        note: note.trim() || undefined,
      });

      setActiveSeed(res.randomSeed);
      setActiveGroups(res.groups);
      setRevealSteps(res.revealSteps);
      setRevealedCount(res.revealSteps.length);
      setMatches(res.matches);
      setRandomSeed(res.randomSeed);
      setSuccessMsg(
        `${res.reDraw ? "Bốc thăm lại" : "Bốc thăm"} thành công! Seed: ${res.randomSeed} · Đã sinh ${res.matches.length} trận đấu (${res.stages.length} giai đoạn).`
      );
      await loadEventDrawState(selectedEventId);
    } catch (err) {
      if (axios.isAxiosError(err)) {
        const status = err.response?.status;
        const msg = (err.response?.data as { message?: string } | undefined)?.message;
        setError(msg || `Không thể thực hiện bốc thăm (HTTP ${status ?? "lỗi"}).`);
      } else {
        setError("Có lỗi xảy ra khi thực hiện bốc thăm.");
      }
    } finally {
      setExecuting(false);
    }
  };

  const handleReplayFromHistory = (item: DrawHistoryItem) => {
    setRandomSeed(item.randomSeed);
    const fmt = item.inputSnapshot?.drawFormat as DrawFormat | undefined;
    if (fmt) setDrawFormat(fmt);
    const gc = item.inputSnapshot?.groupCount as number | undefined;
    if (gc && gc >= 2) setGroupCount(gc);
    const qpg = item.inputSnapshot?.qualifiersPerGroup as number | undefined;
    if (qpg && qpg >= 1) setQualifiersPerGroup(qpg);

    const snapGroups = (item.resultSnapshot?.groups as DrawGroupDto[] | undefined) || [];
    const snapSteps = (item.resultSnapshot?.revealSteps as DrawRevealStepDto[] | undefined) || [];
    setActiveSeed(item.randomSeed);
    setActiveGroups(snapGroups);
    setRevealSteps(snapSteps);
    setRevealedCount(0);
    setSuccessMsg(
      `Đã nạp seed "${item.randomSeed}" từ lịch sử (#${item.id}). Bạn có thể bấm "Mở lượt tiếp theo" để trình chiếu hoặc bấm "Thực hiện bốc thăm" để tái lập.`
    );
  };

  // Build visible groups strictly from Backend's revealSteps[0..revealedCount]
  const visibleGroups = useMemo(() => {
    if (revealSteps.length === 0) return activeGroups;
    const shownSteps = revealSteps.slice(0, revealedCount);
    return activeGroups.map((grp) => ({
      ...grp,
      teams: shownSteps
        .filter((s) => s.groupName === grp.groupName)
        .map((s) => ({
          teamId: s.teamId,
          teamName: s.teamName,
          seedNumber: s.seedNumber,
          groupId: grp.groupId,
          groupName: grp.groupName,
        })),
    }));
  }, [activeGroups, revealSteps, revealedCount]);

  return (
    <div className="space-y-6">
      {/* Event Selector & Config Bar */}
      <form
        onSubmit={handleExecuteDraw}
        className="space-y-5 rounded-2xl border border-white/[.08] bg-[#091a21] p-6"
      >
        <div className="flex flex-wrap items-center justify-between gap-3">
          <div>
            <p className="text-[10px] font-bold uppercase tracking-[.14em] text-cyan-400">
              Bốc thăm hạt giống tái lập được & Sinh trận tự động (F04 & F05)
            </p>
            <h3 className="mt-1 text-base font-extrabold text-white">
              Cấu hình bốc thăm theo nội dung thi đấu
            </h3>
          </div>
          {events.length > 0 && (
            <label className="flex items-center gap-2 text-xs font-semibold text-slate-300">
              Nội dung:
              <select
                value={selectedEventId ?? ""}
                onChange={(e) => setSelectedEventId(e.target.value ? Number(e.target.value) : null)}
                className="h-9 rounded-xl border border-cyan-500/30 bg-[#041015] px-3 text-xs text-cyan-200 outline-none"
              >
                {events.map((ev) => (
                  <option key={ev.id} value={ev.id}>
                    {ev.name} ({ev.eventCode})
                  </option>
                ))}
              </select>
            </label>
          )}
        </div>

        {error && (
          <div className="flex items-start gap-2 rounded-xl border border-rose-500/35 bg-rose-500/10 p-3.5 text-xs text-rose-200">
            <AlertCircle className="mt-0.5 size-4 shrink-0 text-rose-400" />
            <span>{error}</span>
          </div>
        )}
        {successMsg && (
          <div className="flex items-start gap-2 rounded-xl border border-emerald-500/35 bg-emerald-500/10 p-3.5 text-xs text-emerald-200">
            <CheckCircle2 className="mt-0.5 size-4 shrink-0 text-emerald-400" />
            <span>{successMsg}</span>
          </div>
        )}

        <div className="grid gap-4 md:grid-cols-2 lg:grid-cols-4">
          <label className="block text-xs font-semibold text-slate-300">
            Thể thức bốc thăm
            <select
              value={drawFormat}
              onChange={(e) => setDrawFormat(e.target.value as DrawFormat)}
              className="mt-1.5 h-10 w-full rounded-xl border border-white/10 bg-[#041015] px-3 text-xs text-white outline-none"
            >
              {(Object.keys(FORMAT_LABELS) as DrawFormat[]).map((f) => (
                <option key={f} value={f}>
                  {FORMAT_LABELS[f]}
                </option>
              ))}
            </select>
          </label>

          {drawFormat === "GROUP_KNOCKOUT" && (
            <>
              <label className="block text-xs font-semibold text-slate-300">
                Số bảng đấu
                <input
                  type="number"
                  min={2}
                  max={8}
                  value={groupCount}
                  onChange={(e) => setGroupCount(Number(e.target.value))}
                  className="mt-1.5 h-10 w-full rounded-xl border border-white/10 bg-[#041015] px-3 text-xs text-white"
                />
              </label>
              <label className="block text-xs font-semibold text-slate-300">
                Đội đi tiếp / bảng
                <input
                  type="number"
                  min={1}
                  max={4}
                  value={qualifiersPerGroup}
                  onChange={(e) => setQualifiersPerGroup(Number(e.target.value))}
                  className="mt-1.5 h-10 w-full rounded-xl border border-white/10 bg-[#041015] px-3 text-xs text-white"
                />
              </label>
            </>
          )}

          <label className="block text-xs font-semibold text-slate-300">
            Random Seed (để trống để tự sinh)
            <input
              value={randomSeed}
              onChange={(e) => setRandomSeed(e.target.value)}
              placeholder="VD: TOURNEY-2026-SEED1"
              className="mt-1.5 h-10 w-full rounded-xl border border-white/10 bg-[#041015] px-3 font-mono text-xs text-cyan-200 outline-none focus:border-cyan-500/60"
            />
          </label>

          <label className="block text-xs font-semibold text-slate-300">
            Ghi chú lịch sử (tùy chọn)
            <input
              value={note}
              onChange={(e) => setNote(e.target.value)}
              placeholder="VD: Bốc thăm chính thức"
              className="mt-1.5 h-10 w-full rounded-xl border border-white/10 bg-[#041015] px-3 text-xs text-white outline-none"
            />
          </label>
        </div>

        {/* Approved Candidates & Seed Assignment */}
        <div className="border-t border-white/[.06] pt-4">
          <div className="mb-3 flex items-center justify-between">
            <span className="flex items-center gap-2 text-xs font-bold text-white">
              <Users className="size-4 text-cyan-400" />
              Đội / VĐV đã duyệt ({candidates.length}) — Gán hạt giống (tùy chọn)
            </span>
          </div>

          {loading ? (
            <div className="flex items-center gap-2 py-4 text-xs text-slate-400">
              <Loader2 className="size-4 animate-spin text-cyan-400" /> Đang tải danh sách đội đã duyệt...
            </div>
          ) : candidates.length === 0 ? (
            <p className="rounded-xl border border-white/[.06] bg-[#041015] p-4 text-xs text-slate-400">
              Chưa có đội/VĐV nào được duyệt (`APPROVED`) trong nội dung này. Vui lòng duyệt hồ sơ ở tab{" "}
              <b>Đội &amp; Đăng ký</b> trước khi bốc thăm.
            </p>
          ) : (
            <div className="grid gap-2.5 sm:grid-cols-2 lg:grid-cols-4">
              {candidates.map((c) => (
                <div
                  key={c.teamId}
                  className="flex items-center justify-between gap-2 rounded-xl border border-white/[.07] bg-[#041015] px-3 py-2.5"
                >
                  <span className="truncate text-xs font-semibold text-white">{c.teamName}</span>
                  <input
                    type="number"
                    min={1}
                    max={candidates.length}
                    value={teamSeeds[c.teamId] || ""}
                    onChange={(e) =>
                      setTeamSeeds((prev) => ({ ...prev, [c.teamId]: e.target.value }))
                    }
                    placeholder="Seed"
                    title="Thứ tự hạt giống (1, 2, 3...)"
                    className="h-8 w-16 rounded-lg border border-amber-400/25 bg-[#091a21] px-2 text-center text-xs text-amber-300 outline-none focus:border-amber-400"
                  />
                </div>
              ))}
            </div>
          )}
        </div>

        <div className="flex justify-end">
          <button
            type="submit"
            disabled={executing || candidates.length < 2}
            className="inline-flex items-center gap-2 rounded-xl bg-cyan-600 px-6 py-2.5 text-xs font-bold text-white shadow-lg shadow-cyan-950 hover:bg-cyan-500 disabled:opacity-50"
          >
            {executing ? <Loader2 className="size-4 animate-spin" /> : <Sparkles className="size-4" />}
            {matches.length > 0 ? "Bốc thăm lại & Sinh lại trận" : "Thực hiện bốc thăm & Sinh trận"}
          </button>
        </div>
      </form>

      {/* Reveal Presentation Controls (strictly backed by Backend revealSteps) */}
      {activeGroups.length > 0 && (
        <>
          <div className="flex flex-col justify-between gap-4 rounded-2xl border border-white/[.08] bg-[#091a21] p-5 lg:flex-row lg:items-center">
            <div className="flex flex-wrap items-center gap-3 text-xs text-slate-300">
              {activeSeed && (
                <span className="inline-flex items-center gap-1.5 rounded-lg border border-emerald-400/25 bg-emerald-500/10 px-3 py-1 font-mono font-bold text-emerald-300">
                  <Shield className="size-3.5" /> Seed: {activeSeed}
                </span>
              )}
              <span className="text-slate-400">
                Kết quả trả trực tiếp từ Backend · Trình chiếu theo đúng thứ tự mở lá thăm
              </span>
            </div>
            {revealSteps.length > 0 && (
              <div className="flex flex-wrap items-center gap-2">
                <button
                  type="button"
                  onClick={() => setRevealedCount(0)}
                  className="inline-flex items-center gap-1.5 rounded-xl border border-white/10 bg-white/[.04] px-4 py-2 text-xs font-bold text-slate-200 hover:border-cyan-400/40"
                >
                  <RotateCcw className="size-3.5" /> Trình chiếu từ đầu
                </button>
                <button
                  type="button"
                  onClick={() => setRevealedCount((c) => Math.min(revealSteps.length, c + 1))}
                  disabled={revealedCount >= revealSteps.length}
                  className="inline-flex items-center gap-1.5 rounded-xl bg-cyan-600 px-4 py-2 text-xs font-bold text-white hover:bg-cyan-500 disabled:opacity-40"
                >
                  <Play className="size-3.5" /> Mở lượt tiếp theo ({revealedCount}/{revealSteps.length})
                </button>
              </div>
            )}
          </div>

          {/* Group Boards */}
          <div className="grid gap-5 md:grid-cols-2">
            {visibleGroups.map((grp) => {
              const targetCount =
                activeGroups.find((g) => g.groupName === grp.groupName)?.teams.length || grp.teams.length;
              return (
                <div
                  key={grp.groupName}
                  className="rounded-2xl border border-white/[.08] bg-[#091a21] p-5"
                >
                  <div className="mb-4 flex items-center justify-between">
                    <h4 className="text-base font-extrabold text-white">{grp.groupName}</h4>
                    <span className="text-xs text-slate-500">
                      {grp.teams.length} / {targetCount} đội
                    </span>
                  </div>
                  <div className="space-y-2">
                    {Array.from({ length: targetCount }, (_, idx) => {
                      const team = grp.teams[idx];
                      return team ? (
                        <div
                          key={team.teamId}
                          className="flex items-center justify-between rounded-xl border border-cyan-500/20 bg-cyan-500/[.06] px-4 py-2.5"
                        >
                          <div className="flex items-center gap-3">
                            <span className="flex size-6 items-center justify-center rounded-md bg-cyan-600/30 text-xs font-bold text-cyan-300">
                              {idx + 1}
                            </span>
                            <b className="text-sm text-white">{team.teamName}</b>
                          </div>
                          {team.seedNumber !== null && (
                            <span className="rounded-full border border-amber-400/30 bg-amber-400/10 px-2.5 py-0.5 text-[10px] font-bold text-amber-300">
                              Hạt giống #{team.seedNumber}
                            </span>
                          )}
                        </div>
                      ) : (
                        <div
                          key={`empty-${idx}`}
                          className="flex items-center justify-between rounded-xl border border-dashed border-white/10 px-4 py-2.5 text-xs text-slate-600"
                        >
                          <span>Vị trí {idx + 1} — Chờ mở lá thăm...</span>
                          <Shuffle className="size-3.5" />
                        </div>
                      );
                    })}
                  </div>
                </div>
              );
            })}
          </div>
        </>
      )}

      {/* Generated Matches & Bracket Links */}
      <div className="rounded-2xl border border-white/[.08] bg-[#091a21] p-5">
        <h3 className="mb-3 flex items-center gap-2 text-sm font-bold text-white">
          <GitBranch className="size-4 text-cyan-400" />
          Danh sách trận đấu &amp; nhánh đấu đã sinh ({matches.length} trận)
        </h3>
        {matches.length === 0 ? (
          <p className="rounded-xl border border-white/[.06] bg-[#041015] p-4 text-xs text-slate-500">
            Chưa có trận đấu nào cho nội dung này. Bấm "Thực hiện bốc thăm &amp; Sinh trận" ở trên.
          </p>
        ) : (
          <div className="grid gap-2.5 md:grid-cols-2 xl:grid-cols-3">
            {matches.map((m) => (
              <div
                key={m.id}
                className="rounded-xl border border-white/[.07] bg-[#041015] p-3.5 text-xs"
              >
                <div className="mb-2 flex items-center justify-between gap-2">
                  <span className="font-mono font-bold text-cyan-300">{m.matchCode}</span>
                  <div className="flex items-center gap-1.5 text-[10px]">
                    {m.groupName && (
                      <span className="rounded bg-white/[.06] px-1.5 py-0.5 text-slate-300">
                        {m.groupName}
                      </span>
                    )}
                    <span className="rounded bg-cyan-500/10 px-1.5 py-0.5 font-semibold text-cyan-300">
                      {m.stageType || "STAGE"} · V{m.roundNumber}
                    </span>
                    {m.bye && (
                      <span className="rounded bg-amber-400/15 px-1.5 py-0.5 font-bold text-amber-300">
                        BYE
                      </span>
                    )}
                  </div>
                </div>
                <div className="flex items-center justify-between gap-2 text-sm font-bold text-white">
                  <span className="truncate">{m.teamAName || "Chờ xác định"}</span>
                  <span className="text-[10px] font-normal text-slate-500">vs</span>
                  <span className="truncate text-right">
                    {m.bye ? "BYE (Đi tiếp)" : m.teamBName || "Chờ xác định"}
                  </span>
                </div>
                {m.nextMatchId && (
                  <p className="mt-2 text-[10px] text-slate-500">
                    Đội thắng → Trận #{m.nextMatchId} (Slot {m.nextMatchSlot})
                  </p>
                )}
              </div>
            ))}
          </div>
        )}
      </div>

      {/* Draw History */}
      <div className="rounded-2xl border border-white/[.07] bg-[#091a21] p-5">
        <h3 className="mb-3 flex items-center gap-2 text-sm font-bold text-white">
          <History className="size-4 text-cyan-400" /> Lịch sử bốc thăm ({history.length})
        </h3>
        {history.length === 0 ? (
          <p className="rounded-xl border border-white/[.06] bg-[#041015] p-4 text-xs text-slate-500">
            Chưa có lịch sử bốc thăm nào cho nội dung này.
          </p>
        ) : (
          <div className="space-y-2.5">
            {history.map((h) => (
              <div
                key={h.id}
                className="flex flex-col justify-between gap-3 rounded-xl border border-white/[.06] bg-[#041015] p-3.5 text-xs sm:flex-row sm:items-center"
              >
                <div>
                  <div className="flex flex-wrap items-center gap-2">
                    <b className="text-white">{h.note || h.drawType}</b>
                    <span className="rounded bg-white/[.06] px-1.5 py-0.5 text-[10px] text-slate-300">
                      {h.drawType}
                    </span>
                  </div>
                  <p className="mt-1 text-slate-400">
                    Seed: <span className="font-mono font-bold text-cyan-300">{h.randomSeed}</span> ·{" "}
                    {new Date(h.drawnAt).toLocaleString("vi-VN")}
                  </p>
                </div>
                <button
                  type="button"
                  onClick={() => handleReplayFromHistory(h)}
                  className="inline-flex shrink-0 items-center gap-1.5 rounded-lg border border-cyan-500/30 bg-cyan-500/10 px-3 py-1.5 text-xs font-bold text-cyan-200 hover:bg-cyan-500/20"
                >
                  <RotateCcw className="size-3.5" /> Nạp &amp; Tái lập Seed
                </button>
              </div>
            ))}
          </div>
        )}
      </div>
    </div>
  );
}
