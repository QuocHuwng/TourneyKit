import { AlertTriangle, CheckCircle2, Dices, Shield } from "lucide-react";
import { useTournamentStore } from "@/stores/tournamentStore";
import type { Tournament } from "@/types/common";

interface StandingsManagementTabProps {
  tournament: Tournament;
}

export function StandingsManagementTab({ tournament }: StandingsManagementTabProps) {
  const { standings, tieBreakSeed, resolveStandingTieBreak } = useTournamentStore();

  const groupA = standings.filter((s) => s.groupName === "Bảng A");
  const groupB = standings.filter((s) => s.groupName === "Bảng B");

  const runTieBreakDraw = () => {
    const seed = `TB-${Date.now().toString().slice(-6)}`;
    const winner = Number(seed.slice(-1)) % 2 === 0 ? "The Warriors" : "Phoenix FC";
    resolveStandingTieBreak(winner, seed);
  };

  return (
    <div className="space-y-6">
      {/* Ranking rule summary */}
      <div className="flex flex-wrap items-center justify-between gap-3 rounded-2xl border border-white/[.07] bg-[#091a21] p-4 text-xs text-slate-300">
        <div>
          <span className="font-bold text-white">Quy tắc tính điểm: </span>
          Thắng {tournament.pointsWin} · Hòa {tournament.pointsDraw} · Thua {tournament.pointsLoss}
        </div>
        <div className="flex flex-wrap items-center gap-1.5">
          <span className="text-slate-500">Thứ tự tiêu chí phụ:</span>
          {tournament.tieBreakers.map((tb, idx) => (
            <span
              key={tb}
              className="rounded-md border border-white/10 bg-white/[.04] px-2 py-0.5 text-[11px] font-semibold text-cyan-300"
            >
              {idx + 1}. {tb}
            </span>
          ))}
        </div>
      </div>

      {/* Tie-breaker banner for Group B */}
      {!tieBreakSeed ? (
        <div className="flex flex-col justify-between gap-4 rounded-2xl border border-amber-400/25 bg-amber-400/[.06] p-5 sm:flex-row sm:items-center">
          <div className="flex items-start gap-3">
            <AlertTriangle className="mt-0.5 size-5 shrink-0 text-amber-400" />
            <div>
              <h3 className="text-sm font-bold text-white">
                Phát hiện đồng hạng tuyệt đối ở Bảng B (The Warriors & Phoenix FC)
              </h3>
              <p className="mt-1 text-xs text-slate-300">
                Cả 2 đội bằng nhau ở tất cả chỉ số (4 điểm, hiệu số 0, 4 bàn thắng, đối đầu hòa 1-1). Theo luật giải, cần bốc thăm phá hòa có lưu seed.
              </p>
            </div>
          </div>
          <button
            onClick={runTieBreakDraw}
            className="inline-flex shrink-0 items-center gap-2 rounded-xl bg-amber-500 px-4 py-2.5 text-xs font-extrabold text-slate-950 hover:bg-amber-400"
          >
            <Dices className="size-4" /> Bốc thăm phá hòa (lưu seed)
          </button>
        </div>
      ) : (
        <div className="flex items-center justify-between rounded-2xl border border-emerald-400/25 bg-emerald-500/10 p-4 text-xs text-emerald-200">
          <span className="flex items-center gap-2">
            <CheckCircle2 className="size-4 text-emerald-400" /> Đã phân định hạng 2 Bảng B bằng bốc thăm phá hòa và ghi vào audit_logs.
          </span>
          <span className="inline-flex items-center gap-1 font-mono font-bold text-emerald-300">
            <Shield className="size-3.5" /> Seed: {tieBreakSeed}
          </span>
        </div>
      )}

      {/* Tables */}
      <div className="grid gap-6 xl:grid-cols-2">
        {[
          { title: "Bảng A", rows: groupA },
          { title: "Bảng B", rows: groupB },
        ].map((grp) => (
          <div
            key={grp.title}
            className="overflow-hidden rounded-2xl border border-white/[.07] bg-[#091a21]"
          >
            <div className="border-b border-white/[.06] px-5 py-3.5">
              <h3 className="text-sm font-extrabold text-white">{grp.title}</h3>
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
                key={r.teamName}
                className="grid grid-cols-[36px_1fr_repeat(6,38px)] items-center border-b border-white/[.05] px-4 py-3.5 text-center text-xs last:border-0"
              >
                <b className={r.rank <= 2 ? "text-cyan-400" : "text-slate-500"}>{r.rank}</b>
                <div className="flex items-center gap-2 text-left">
                  <b className="text-white">{r.teamName}</b>
                  {r.tieBreakWon && (
                    <span className="rounded bg-amber-400/15 px-1.5 py-0.5 text-[9px] font-bold text-amber-300">
                      Thắng bốc thăm
                    </span>
                  )}
                </div>
                <span className="text-slate-400">{r.played}</span>
                <span className="text-slate-400">{r.won}</span>
                <span className="text-slate-400">{r.drawn}</span>
                <span className="text-slate-400">{r.lost}</span>
                <span className="text-slate-300">{r.goalDiff > 0 ? `+${r.goalDiff}` : r.goalDiff}</span>
                <b className="text-white">{r.points}</b>
              </div>
            ))}
          </div>
        ))}
      </div>
    </div>
  );
}
