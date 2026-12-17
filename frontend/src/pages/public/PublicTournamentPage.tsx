import { useEffect, useState } from "react";
import { Link, useParams } from "react-router-dom";
import {
  ArrowLeft,
  Calendar,
  Clock,
  EyeOff,
  Loader2,
  MapPin,
  Settings,
  Sparkles,
  Trophy,
  Users,
} from "lucide-react";
import { SectionTitle } from "@/components/common/SectionTitle";
import { Logo } from "@/components/ui/Logo";
import { StatusPill } from "@/components/ui/StatusPill";
import { SPORT_IMAGE_MAP, SPORT_MARKS, SPORT_VISUAL_MAP } from "@/constants/sports";
import { AiAssistantDrawer } from "@/features/ai/components/AiAssistantDrawer";
import { BracketTree } from "@/features/match/components/BracketTree";
import type { MatchWithResultDto } from "@/features/match/matchResultApi";
import type { TournamentStandingsResponse } from "@/features/standing/standingsApi";
import {
  getPublicTournamentStandingsApi,
  listPublicTournamentEventsApi,
  listPublicTournamentMatchesApi,
  listPublicTournamentTeamsApi,
  type PublicEventSummaryDto,
  type PublicTeamSummaryDto,
} from "@/features/tournament/publicTournamentApi";
import {
  type BackendTournament,
  getPublicTournamentByCodeApi,
  mapBackendStatusLabel,
} from "@/features/tournament/tournamentApi";
import { useAuthStore } from "@/stores/authStore";
import type { SportType } from "@/types/common";

const TABS = ["Lịch đấu", "Bảng xếp hạng", "Nhánh đấu", "Đội"] as const;

export function PublicTournamentPage() {
  const { code } = useParams();
  const { isAuthenticated } = useAuthStore();
  const [tournament, setTournament] = useState<BackendTournament | null>(null);
  const [events, setEvents] = useState<PublicEventSummaryDto[]>([]);
  const [selectedEventId, setSelectedEventId] = useState<number | null>(null);
  const [matches, setMatches] = useState<MatchWithResultDto[]>([]);
  const [standings, setStandings] = useState<TournamentStandingsResponse | null>(null);
  const [teams, setTeams] = useState<PublicTeamSummaryDto[]>([]);

  const [loading, setLoading] = useState(true);
  const [tabLoading, setTabLoading] = useState(false);
  const [activeTab, setActiveTab] = useState<(typeof TABS)[number]>("Lịch đấu");
  const [chatOpen, setChatOpen] = useState(false);

  // 1. Load tournament + public events
  useEffect(() => {
    if (!code) return;
    let active = true;
    setLoading(true);
    Promise.all([
      getPublicTournamentByCodeApi(code),
      listPublicTournamentEventsApi(code).catch(() => []),
    ])
      .then(([bt, evList]) => {
        if (!active) return;
        setTournament(bt);
        setEvents(evList);
        setSelectedEventId(evList.length > 0 ? evList[0].id : null);
      })
      .catch(() => {
        if (active) setTournament(null);
      })
      .finally(() => {
        if (active) setLoading(false);
      });
    return () => {
      active = false;
    };
  }, [code]);

  // 2. Load real matches, standings & approved teams for selectedEventId (strict event isolation)
  useEffect(() => {
    if (!code || !tournament) return;
    let active = true;
    setTabLoading(true);
    Promise.all([
      listPublicTournamentMatchesApi(code, selectedEventId).catch(() => []),
      getPublicTournamentStandingsApi(code, { eventId: selectedEventId }).catch(() => null),
      listPublicTournamentTeamsApi(code, selectedEventId).catch(() => []),
    ])
      .then(([mList, stData, tList]) => {
        if (!active) return;
        setMatches(mList);
        setStandings(stData);
        setTeams(tList);
      })
      .finally(() => {
        if (active) setTabLoading(false);
      });
    return () => {
      active = false;
    };
  }, [code, tournament, selectedEventId]);

  if (loading) {
    return (
      <div className="flex min-h-screen items-center justify-center gap-2 bg-[#041015] text-sm text-slate-400">
        <Loader2 className="size-5 animate-spin text-cyan-400" /> Đang tải trang giải đấu...
      </div>
    );
  }

  if (!tournament) {
    return (
      <div className="flex min-h-screen flex-col items-center justify-center bg-[#041015] px-5 text-center text-slate-100">
        <h1 className="text-2xl font-extrabold text-white">Không tìm thấy giải đấu</h1>
        <p className="mt-2 text-xs text-slate-400">Đường dẫn `/t/{code}` không tồn tại hoặc giải chưa công bố.</p>
        <Link to="/" className="mt-5 rounded-xl bg-cyan-600 px-5 py-2.5 text-xs font-bold text-white">
          Về trang chủ
        </Link>
      </div>
    );
  }

  const sportKey = (tournament.sport as SportType) in SPORT_VISUAL_MAP ? (tournament.sport as SportType) : "Khác";
  const sportMark = SPORT_MARKS[sportKey] || "★";
  const heroBgUrl = SPORT_IMAGE_MAP[SPORT_VISUAL_MAP[sportKey]] || "/images/sports/stadium-night.png";
  const statusLabel = mapBackendStatusLabel(tournament.status);
  const nonByeMatches = matches.filter((m) => !m.bye);

  return (
    <div className="min-h-screen bg-[#041015] text-slate-100">
      <header className="border-b border-white/[.07] bg-[#061219]">
        <div className="mx-auto flex h-16 max-w-[1280px] items-center justify-between px-4 lg:px-8">
          <div className="flex items-center gap-4">
            <Link to="/">
              <Logo />
            </Link>
            <Link
              to="/"
              className="hidden items-center gap-1 text-xs font-semibold text-slate-400 hover:text-white sm:inline-flex"
            >
              <ArrowLeft className="size-3.5" /> Danh sách giải
            </Link>
          </div>
          <div className="flex items-center gap-2">
            {isAuthenticated && (
              <Link
                to={`/organizer/tournaments/${tournament.id}`}
                className="inline-flex items-center gap-1.5 rounded-lg border border-white/10 px-3 py-2 text-xs font-semibold text-slate-300 hover:border-cyan-400/40 hover:text-white"
              >
                <Settings className="size-3.5" /> Workspace BTC
              </Link>
            )}
            <button
              onClick={() => setChatOpen((o) => !o)}
              className="inline-flex items-center gap-1.5 rounded-lg bg-teal-600 px-3 py-2 text-xs font-bold text-white hover:bg-teal-500"
            >
              <Sparkles className="size-3.5" /> Hỏi AI
            </button>
          </div>
        </div>
      </header>

      <section className="relative overflow-hidden border-b border-white/[.07]">
        <div
          className="absolute inset-0 bg-cover bg-center opacity-55"
          style={{
            backgroundImage: `linear-gradient(90deg,#080d15 30%,rgba(8,13,21,.7)),url('${heroBgUrl}')`,
          }}
        />
        <div className="relative mx-auto max-w-[1280px] px-4 py-8 lg:px-8 lg:py-11">
          <div className="mb-4 flex flex-wrap items-center gap-2">
            <span className="rounded-md bg-cyan-500/15 px-2.5 py-1 text-[10px] font-bold uppercase tracking-wider text-cyan-300">
              {sportMark} {tournament.sport}
            </span>
            <StatusPill status={statusLabel} />
            {tournament.visibility === "INTERNAL" && (
              <span className="inline-flex items-center gap-1 rounded-full border border-amber-400/25 bg-amber-400/10 px-2.5 py-1 text-[10px] font-bold text-amber-300">
                <EyeOff className="size-3" /> Giải Nội bộ (chỉ xem qua link)
              </span>
            )}
          </div>
          <h1 className="max-w-2xl text-2xl font-extrabold tracking-[-.04em] text-white lg:text-4xl">
            {tournament.title}
          </h1>
          <div className="mt-4 flex flex-wrap items-center gap-x-6 gap-y-2 text-xs text-slate-300">
            <span className="flex items-center gap-2">
              <Calendar className="size-4 text-cyan-400" />{" "}
              {tournament.startDate ? `${tournament.startDate} — ${tournament.endDate || ""}` : "Đang mở đăng ký"}
            </span>
            <span className="flex items-center gap-2">
              <MapPin className="size-4 text-cyan-400" /> {tournament.venueAddress || "Sân thi đấu nội bộ"}
            </span>
            {events.length > 0 && (
              <select
                value={selectedEventId ?? ""}
                onChange={(e) => setSelectedEventId(e.target.value ? Number(e.target.value) : null)}
                className="rounded-lg border border-white/15 bg-[#061219]/90 px-3 py-1.5 text-xs font-semibold text-white outline-none focus:border-cyan-400/50"
              >
                {events.map((ev) => (
                  <option key={ev.id} value={ev.id}>
                    Nội dung: {ev.name}
                  </option>
                ))}
              </select>
            )}
          </div>
        </div>
      </section>

      <nav className="sticky top-0 z-20 flex overflow-x-auto border-b border-white/[.07] bg-[#061219]/95 px-2 backdrop-blur-xl lg:px-[max(2rem,calc((100%-1280px)/2))]">
        {TABS.map((t) => (
          <button
            key={t}
            onClick={() => setActiveTab(t)}
            className={`relative shrink-0 px-4 py-4 text-xs font-bold transition ${
              activeTab === t ? "text-white" : "text-slate-500 hover:text-slate-300"
            }`}
          >
            {t}
            {activeTab === t && (
              <span className="absolute inset-x-3 bottom-0 h-0.5 bg-cyan-500" />
            )}
          </button>
        ))}
      </nav>

      <main
        className={`mx-auto max-w-[1280px] px-4 py-7 transition-[padding] lg:px-8 lg:py-9 ${
          chatOpen ? "xl:pr-[415px]" : ""
        }`}
      >
        {tabLoading ? (
          <div className="flex min-h-[200px] items-center justify-center gap-2 text-xs text-slate-400">
            <Loader2 className="size-4 animate-spin text-cyan-400" /> Đang tải dữ liệu giải đấu...
          </div>
        ) : (
          <>
            {activeTab === "Lịch đấu" && (
              <div>
                <SectionTitle eyebrow="Lịch thi đấu" title="Lịch thi đấu & Kết quả chính thức" />
                {nonByeMatches.length === 0 ? (
                  <div className="rounded-2xl border border-dashed border-white/10 bg-[#091a21]/60 p-8 text-center text-xs text-slate-400">
                    Giải đấu hiện đang ở trạng thái <b className="text-white">{statusLabel}</b>. Lịch thi đấu sẽ hiển thị sau khi Ban tổ chức hoàn tất bốc thăm và xếp lịch.
                  </div>
                ) : (
                  <div className="space-y-3">
                    {nonByeMatches.map((m) => (
                      <div
                        key={m.matchId}
                        className="flex flex-col justify-between gap-3 rounded-2xl border border-white/[.07] bg-[#091a21] p-4 sm:flex-row sm:items-center"
                      >
                        <div>
                          <span className="text-[10px] font-bold uppercase tracking-wider text-cyan-400">
                            {m.groupName || m.stageName} · {m.matchCode}
                          </span>
                          <div className="mt-1 flex flex-wrap items-center gap-2 text-sm font-bold text-white">
                            <span>{m.teamAName}</span>
                            <span className="rounded bg-white/[.07] px-2.5 py-0.5 text-cyan-300">
                              {m.resultStatus === "CONFIRMED" && m.scoreA != null ? m.scoreA : "-"} :{" "}
                              {m.resultStatus === "CONFIRMED" && m.scoreB != null ? m.scoreB : "-"}
                            </span>
                            <span>{m.teamBName}</span>
                          </div>
                        </div>
                        <div className="flex flex-wrap items-center gap-3 text-xs text-slate-400">
                          {m.scheduledDate && (
                            <span className="inline-flex items-center gap-1">
                              <Clock className="size-3.5 text-cyan-400/80" />
                              {m.scheduledDate} {m.scheduledStartTime?.slice(0, 5)}
                            </span>
                          )}
                          {m.venueName && (
                            <span className="inline-flex items-center gap-1">
                              <MapPin className="size-3.5 text-cyan-400/80" />
                              {m.venueName}
                            </span>
                          )}
                        </div>
                      </div>
                    ))}
                  </div>
                )}
              </div>
            )}

            {activeTab === "Bảng xếp hạng" && (
              <div>
                <SectionTitle eyebrow="Vòng bảng" title="Bảng xếp hạng chính thức" />
                {!standings || standings.groups.length === 0 ? (
                  <div className="rounded-2xl border border-dashed border-white/10 bg-[#091a21]/60 p-8 text-center text-xs text-slate-400">
                    Chưa có bảng xếp hạng cho nội dung này.
                  </div>
                ) : (
                  <div className="grid gap-6 xl:grid-cols-2">
                    {standings.groups.map((grp) => (
                      <div
                        key={grp.groupId ?? grp.groupName}
                        className="overflow-hidden rounded-2xl border border-white/[.07] bg-[#091a21]"
                      >
                        <div className="border-b border-white/[.06] px-5 py-3.5">
                          <h3 className="text-sm font-extrabold text-white">{grp.groupName}</h3>
                        </div>
                        <div className="grid grid-cols-[36px_1fr_repeat(6,38px)] border-b border-white/[.06] px-4 py-3 text-center text-[10px] font-bold uppercase text-slate-500">
                          <span>#</span>
                          <span className="text-left">Đội</span>
                          <span>Tr</span>
                          <span>Th</span>
                          <span>H</span>
                          <span>B</span>
                          <span>HS</span>
                          <span>Đ</span>
                        </div>
                        {grp.rows.map((r) => (
                          <div
                            key={r.teamId}
                            className="grid grid-cols-[36px_1fr_repeat(6,38px)] items-center border-b border-white/[.05] px-4 py-3 text-center text-xs last:border-0"
                          >
                            <b className={r.rank <= 2 ? "text-cyan-400" : "text-slate-500"}>{r.rank}</b>
                            <b className="truncate text-left text-white">{r.teamName}</b>
                            <span className="text-slate-400">{r.played}</span>
                            <span className="text-emerald-300">{r.won}</span>
                            <span className="text-slate-400">{r.drawn}</span>
                            <span className="text-rose-300/80">{r.lost}</span>
                            <span className="text-slate-300">{r.goalDiff > 0 ? `+${r.goalDiff}` : r.goalDiff}</span>
                            <b className="text-white">{r.points}</b>
                          </div>
                        ))}
                      </div>
                    ))}
                  </div>
                )}
              </div>
            )}

            {activeTab === "Nhánh đấu" && (
              <div>
                <SectionTitle eyebrow="Vòng loại trực tiếp" title="Sơ đồ nhánh đấu" />
                <BracketTree matches={matches} />
              </div>
            )}

            {activeTab === "Đội" && (
              <div className="space-y-4">
                <SectionTitle eyebrow="Đăng ký đội" title={`Danh sách đội tham dự (${teams.length})`} />
                <div className="rounded-2xl border border-white/[.07] bg-[#091a21] p-5 text-xs text-slate-300">
                  Mã mời tham gia giải:{" "}
                  <span className="rounded bg-cyan-500/15 px-2 py-0.5 font-mono font-bold text-cyan-300">
                    {tournament.inviteCode}
                  </span>{" "}
                  ·{" "}
                  <Link to={`/join/${tournament.inviteCode}`} className="font-bold text-cyan-400 hover:underline">
                    Đăng ký đội ngay →
                  </Link>
                </div>
                {teams.length > 0 && (
                  <div className="grid gap-3 sm:grid-cols-2 lg:grid-cols-3">
                    {teams.map((tm) => (
                      <div
                        key={tm.teamId}
                        className="flex items-center justify-between rounded-xl border border-white/[.07] bg-[#091a21] px-4 py-3 text-xs"
                      >
                        <span className="flex items-center gap-2 font-bold text-white">
                          <Users className="size-3.5 text-cyan-400" /> {tm.name}
                        </span>
                        <span className="flex items-center gap-1.5 text-[10px] text-slate-400">
                          {tm.groupName && <span>{tm.groupName}</span>}
                          {tm.seedNumber != null && (
                            <span className="inline-flex items-center gap-0.5 rounded bg-amber-400/15 px-1.5 py-0.5 font-bold text-amber-300">
                              <Trophy className="size-2.5" /> #{tm.seedNumber}
                            </span>
                          )}
                        </span>
                      </div>
                    ))}
                  </div>
                )}
              </div>
            )}
          </>
        )}
      </main>

      {!chatOpen && (
        <button
          onClick={() => setChatOpen(true)}
          className="fixed bottom-5 right-5 z-30 flex items-center gap-2 rounded-full bg-teal-600 px-4 py-3 text-sm font-bold text-white shadow-2xl shadow-teal-950 hover:bg-teal-500"
        >
          <Sparkles className="size-5" /> Hỏi AI
        </button>
      )}

      <AiAssistantDrawer
        open={chatOpen}
        onClose={() => setChatOpen(false)}
        tournamentTitle={tournament.title}
        tournamentCode={tournament.code}
        eventId={selectedEventId}
        mode="PUBLIC"
      />
    </div>
  );
}
