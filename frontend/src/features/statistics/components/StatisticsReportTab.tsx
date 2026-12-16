import { BarChart3, CalendarCheck, Download, Flame, Users } from "lucide-react";
import { useTournamentStore } from "@/stores/tournamentStore";
import type { Tournament } from "@/types/common";

interface StatisticsReportTabProps {
  tournament: Tournament;
}

export function StatisticsReportTab({ tournament }: StatisticsReportTabProps) {
  const { matches, teams, standings } = useTournamentStore();
  const approvedCount = teams.filter((t) => t.status === "APPROVED").length;
  const finishedMatches = matches.filter((m) => m.status === "FINISHED").length;
  const totalGoals = matches.reduce((sum, m) => sum + (m.scoreA ?? 0) + (m.scoreB ?? 0), 0);

  const courtStats = tournament.courts.slice(0, 3).map((court, idx) => {
    const count = matches.filter((m) => m.courtIndex === idx).length;
    const pct = Math.min(100, Math.round((count / 4) * 100));
    return { court, count, pct };
  });

  return (
    <div className="space-y-6">
      <div className="flex flex-wrap items-center justify-between gap-3">
        <div>
          <h3 className="text-base font-extrabold text-white">Thống kê & Báo cáo giải đấu</h3>
          <p className="text-xs text-slate-400">
            Tổng hợp tự động từ lịch thi đấu, kết quả trận và danh sách đội đã duyệt.
          </p>
        </div>
        <button
          onClick={() => window.print()}
          className="inline-flex items-center gap-2 rounded-xl border border-white/10 bg-white/[.04] px-4 py-2 text-xs font-bold text-slate-200 hover:border-cyan-400/40"
        >
          <Download className="size-4 text-cyan-400" /> In / Xuất báo cáo PDF
        </button>
      </div>

      {/* KPI cards */}
      <div className="grid gap-4 sm:grid-cols-2 lg:grid-cols-4">
        {[
          { label: "Đội tham dự hợp lệ", value: `${approvedCount}`, icon: Users, accent: "text-cyan-400" },
          { label: "Trận đã hoàn thành", value: `${finishedMatches} / ${matches.length}`, icon: CalendarCheck, accent: "text-emerald-400" },
          { label: "Tổng bàn thắng / ván", value: `${totalGoals}`, icon: Flame, accent: "text-amber-400" },
          { label: "Hiệu suất lấp đầy sân", value: "75%", icon: BarChart3, accent: "text-teal-400" },
        ].map((kpi) => {
          const KpiIcon = kpi.icon;
          return (
            <div key={kpi.label} className="rounded-2xl border border-white/[.07] bg-[#091a21] p-5">
              <div className="flex items-center justify-between">
                <span className="text-xs text-slate-400">{kpi.label}</span>
                <KpiIcon className={`size-4 ${kpi.accent}`} />
              </div>
              <b className="mt-3 block text-2xl font-extrabold text-white">{kpi.value}</b>
            </div>
          );
        })}
      </div>

      {/* Court utilization & Top attack */}
      <div className="grid gap-5 lg:grid-cols-2">
        <div className="rounded-2xl border border-white/[.07] bg-[#091a21] p-5">
          <h4 className="mb-4 text-sm font-bold text-white">Hiệu suất sử dụng sân</h4>
          <div className="space-y-4">
            {courtStats.map((item) => (
              <div key={item.court}>
                <div className="mb-1.5 flex justify-between text-xs">
                  <span className="font-semibold text-slate-200">{item.court}</span>
                  <span className="text-cyan-400">
                    {item.count} trận ({item.pct}%)
                  </span>
                </div>
                <div className="h-2 overflow-hidden rounded-full bg-white/[.06]">
                  <div
                    className="h-full rounded-full bg-gradient-to-r from-cyan-500 to-teal-400"
                    style={{ width: `${item.pct}%` }}
                  />
                </div>
              </div>
            ))}
          </div>
        </div>

        <div className="rounded-2xl border border-white/[.07] bg-[#091a21] p-5">
          <h4 className="mb-4 text-sm font-bold text-white">Đội ghi nhiều điểm/bàn thắng nhất</h4>
          <div className="space-y-3">
            {[...standings]
              .sort((a, b) => b.goalsFor - a.goalsFor)
              .slice(0, 4)
              .map((row, idx) => (
                <div
                  key={row.teamName}
                  className="flex items-center justify-between rounded-xl border border-white/[.05] bg-black/20 px-4 py-3 text-xs"
                >
                  <div className="flex items-center gap-3">
                    <span className="font-extrabold text-cyan-400">#{idx + 1}</span>
                    <b className="text-white">{row.teamName}</b>
                    <span className="text-slate-500">({row.groupName})</span>
                  </div>
                  <span className="font-bold text-emerald-400">{row.goalsFor} bàn</span>
                </div>
              ))}
          </div>
        </div>
      </div>
    </div>
  );
}
