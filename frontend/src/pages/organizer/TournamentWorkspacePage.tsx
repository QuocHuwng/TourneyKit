import axios from "axios";
import { useEffect, useState } from "react";
import { Link, Navigate, useParams } from "react-router-dom";
import { ArrowLeft, ExternalLink, Loader2, Lock } from "lucide-react";
import { Logo } from "@/components/ui/Logo";
import { SPORT_VISUAL_MAP, TOURNAMENT_STEPS } from "@/constants/sports";
import { DrawManagementTab } from "@/features/draw/components/DrawManagementTab";
import { MatchManagementTab } from "@/features/match/components/MatchManagementTab";
import { RegistrationConfigTab } from "@/features/registration/components/RegistrationConfigTab";
import { TeamRegistrationTab } from "@/features/registration/components/TeamRegistrationTab";
import { ScheduleManagementTab } from "@/features/schedule/components/ScheduleManagementTab";
import { StandingsManagementTab } from "@/features/standing/components/StandingsManagementTab";
import { StatisticsReportTab } from "@/features/statistics/components/StatisticsReportTab";
import { SettingsAuditTab } from "@/features/tournament/components/SettingsAuditTab";
import {
  type BackendTournament,
  getOrganizerTournamentApi,
  mapBackendStatusLabel,
} from "@/features/tournament/tournamentApi";
import { useAuthStore } from "@/stores/authStore";
import type { SportType, Tournament, TournamentStatus } from "@/types/common";

const WORKSPACE_TABS = [
  "Đội & Đăng ký",
  "Cấu hình đăng ký",
  "Bốc thăm hạt giống",
  "Lịch thi đấu",
  "Trận đấu & Nhánh đấu",
  "Bảng xếp hạng",
  "Thống kê",
  "Cài đặt & Nhật ký",
] as const;

function toUiTournament(bt: BackendTournament): Tournament {
  const sportKey = (bt.sport as SportType) in SPORT_VISUAL_MAP ? (bt.sport as SportType) : "Khác";
  return {
    id: String(bt.id),
    code: bt.code,
    inviteCode: bt.inviteCode,
    title: bt.title,
    sport: sportKey,
    visual: SPORT_VISUAL_MAP[sportKey],
    status: mapBackendStatusLabel(bt.status) as TournamentStatus,
    visibility: bt.visibility,
    format: bt.format,
    dateRange: bt.startDate ? `${bt.startDate} — ${bt.endDate || ""}` : "Đang mở đăng ký",
    venue: bt.venueAddress || "Sân thi đấu nội bộ",
    courts: bt.venues.length ? bt.venues : ["Sân 1", "Sân 2"],
    matchDurationMinutes: bt.matchDurationMinutes,
    minRestMinutes: bt.minRestMinutes,
    maxMatchesPerDay: bt.maxMatchesPerDay,
    timeWindow: `${bt.timeWindowStart?.slice(0, 5)} – ${bt.timeWindowEnd?.slice(0, 5)}`,
    pointsWin: 3,
    pointsDraw: 1,
    pointsLoss: 0,
    tieBreakers: ["Điểm", "Hiệu số", "Bàn thắng", "Đối đầu"],
    teamCount: 0,
    isLocked: bt.locked,
    isMine: true,
  };
}

export function TournamentWorkspacePage() {
  const { id } = useParams();
  const { user, isAuthenticated } = useAuthStore();
  const [tournament, setTournament] = useState<Tournament | null>(null);
  const [loading, setLoading] = useState(true);
  const [forbidden, setForbidden] = useState(false);
  const [notFound, setNotFound] = useState(false);
  const [activeTab, setActiveTab] = useState<(typeof WORKSPACE_TABS)[number]>("Đội & Đăng ký");

  useEffect(() => {
    if (!isAuthenticated || !id) return;
    let active = true;
    setLoading(true);
    setForbidden(false);
    setNotFound(false);

    getOrganizerTournamentApi(id)
      .then((bt) => {
        if (!active) return;
        setTournament(toUiTournament(bt));
      })
      .catch((err) => {
        if (!active) return;
        if (axios.isAxiosError(err) && err.response?.status === 403) {
          setForbidden(true);
        } else {
          setNotFound(true);
        }
      })
      .finally(() => {
        if (active) setLoading(false);
      });

    return () => {
      active = false;
    };
  }, [id, isAuthenticated]);

  if (!isAuthenticated) {
    return <Navigate to="/login" replace />;
  }
  if (forbidden) {
    return <Navigate to="/403" replace />;
  }
  if (loading) {
    return (
      <div className="flex min-h-screen items-center justify-center gap-2 bg-[#051116] text-sm text-slate-400">
        <Loader2 className="size-5 animate-spin text-cyan-400" /> Đang tải Workspace giải đấu...
      </div>
    );
  }
  if (notFound || !tournament) {
    return (
      <div className="flex min-h-screen flex-col items-center justify-center bg-[#051116] px-5 text-center text-slate-100">
        <h1 className="text-2xl font-extrabold text-white">Không tìm thấy giải đấu</h1>
        <Link
          to="/my-tournaments"
          className="mt-5 rounded-xl bg-cyan-600 px-5 py-2.5 text-xs font-bold text-white"
        >
          Quay về Giải của tôi
        </Link>
      </div>
    );
  }

  const currentStepIdx = Math.max(0, TOURNAMENT_STEPS.indexOf(tournament.status));

  return (
    <div className="min-h-screen bg-[#051116] text-slate-100">
      <header className="border-b border-white/[.07] bg-[#07151b]">
        <div className="flex h-16 items-center justify-between px-5 lg:px-8">
          <div className="flex items-center gap-4">
            <Link to="/my-tournaments" title="Quay lại Giải của tôi">
              <Logo compact />
            </Link>
            <div className="h-6 w-px bg-white/10" />
            <div>
              <div className="text-sm font-bold text-white">{tournament.title}</div>
              <div className="text-[11px] text-slate-400">
                Workspace Ban tổ chức · {tournament.sport}
              </div>
            </div>
          </div>

          <div className="flex items-center gap-3">
            <Link
              to="/my-tournaments"
              className="hidden items-center gap-1 text-xs font-semibold text-slate-400 hover:text-white md:inline-flex"
            >
              <ArrowLeft className="size-3.5" /> Giải của tôi
            </Link>
            <Link
              to={`/t/${tournament.code}`}
              className="inline-flex items-center gap-1.5 rounded-lg border border-white/10 bg-white/[.03] px-3 py-2 text-[11px] font-semibold text-slate-200 hover:border-cyan-400/40"
            >
              <ExternalLink className="size-3.5 text-cyan-400" /> Trang công khai
            </Link>
            {tournament.isLocked && (
              <span className="hidden items-center gap-2 rounded-lg border border-amber-400/20 bg-amber-400/[.07] px-3 py-2 text-[11px] font-semibold text-amber-300 sm:flex">
                <Lock className="size-3.5" /> Dữ liệu đã khóa
              </span>
            )}
            <div className="flex size-8 items-center justify-center rounded-full bg-gradient-to-br from-cyan-400 to-teal-500 text-xs font-extrabold text-slate-950">
              {user?.initials || "TK"}
            </div>
          </div>
        </div>

        <div className="border-t border-white/[.04] px-5 py-4 lg:px-8">
          <div className="mx-auto flex max-w-5xl items-center">
            {TOURNAMENT_STEPS.map((step, i) => (
              <div
                key={step}
                className={`flex min-w-0 items-center ${i < TOURNAMENT_STEPS.length - 1 ? "flex-1" : ""}`}
              >
                <div className="flex items-center gap-2">
                  <span
                    className={`flex size-6 shrink-0 items-center justify-center rounded-full text-[10px] font-bold ${
                      i < currentStepIdx
                        ? "bg-cyan-600 text-white"
                        : i === currentStepIdx
                          ? "bg-cyan-600 text-white ring-4 ring-cyan-500/15"
                          : "border border-white/10 bg-white/5 text-slate-500"
                    }`}
                  >
                    {i < currentStepIdx ? "✓" : i + 1}
                  </span>
                  <span
                    className={`hidden whitespace-nowrap text-[11px] font-semibold sm:block ${
                      i === currentStepIdx
                        ? "text-white"
                        : i < currentStepIdx
                          ? "text-slate-400"
                          : "text-slate-600"
                    }`}
                  >
                    {step}
                  </span>
                </div>
                {i < TOURNAMENT_STEPS.length - 1 && (
                  <span
                    className={`mx-2 h-px flex-1 ${
                      i < currentStepIdx ? "bg-cyan-500/60" : "bg-white/10"
                    }`}
                  />
                )}
              </div>
            ))}
          </div>
        </div>
      </header>

      <div className="border-b border-white/[.07] bg-[#07151b]">
        <nav className="flex overflow-x-auto px-5 lg:px-8">
          {WORKSPACE_TABS.map((tab) => (
            <button
              key={tab}
              onClick={() => setActiveTab(tab)}
              className={`relative shrink-0 px-4 py-4 text-[12px] font-semibold transition ${
                activeTab === tab ? "text-white" : "text-slate-500 hover:text-slate-300"
              }`}
            >
              {tab}
              {activeTab === tab && (
                <span className="absolute inset-x-3 bottom-0 h-0.5 rounded-full bg-cyan-500" />
              )}
            </button>
          ))}
        </nav>
      </div>

      <main className="px-5 py-8 lg:px-8">
        <div className="mx-auto max-w-[1400px]">
          <h1 className="mb-6 text-2xl font-extrabold tracking-tight text-white">{activeTab}</h1>
          {activeTab === "Đội & Đăng ký" && <TeamRegistrationTab tournament={tournament} />}
          {activeTab === "Cấu hình đăng ký" && <RegistrationConfigTab tournament={tournament} />}
          {activeTab === "Bốc thăm hạt giống" && <DrawManagementTab tournament={tournament} />}
          {activeTab === "Lịch thi đấu" && <ScheduleManagementTab tournament={tournament} />}
          {activeTab === "Trận đấu & Nhánh đấu" && <MatchManagementTab tournament={tournament} />}
          {activeTab === "Bảng xếp hạng" && <StandingsManagementTab tournament={tournament} />}
          {activeTab === "Thống kê" && <StatisticsReportTab tournament={tournament} />}
          {activeTab === "Cài đặt & Nhật ký" && (
            <SettingsAuditTab
              tournament={tournament}
              onUpdated={(bt) => setTournament(toUiTournament(bt))}
            />
          )}
        </div>
      </main>
    </div>
  );
}
