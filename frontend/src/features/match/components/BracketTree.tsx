import { CheckCircle2, Trophy } from "lucide-react";
import type { MatchWithResultDto } from "@/features/match/matchResultApi";

interface BracketTreeProps {
  matches?: MatchWithResultDto[];
  onSelectMatch?: (match: MatchWithResultDto) => void;
}

function roundTitle(roundNumber: number, totalRounds: number, matchCount: number): string {
  if (roundNumber === totalRounds && matchCount === 1) return "Chung kết";
  if (roundNumber === totalRounds - 1 && matchCount === 2) return "Bán kết";
  if (roundNumber === totalRounds - 2 && matchCount === 4) return "Tứ kết";
  return `Vòng ${roundNumber}`;
}

export function BracketTree({ matches = [], onSelectMatch }: BracketTreeProps) {
  const knockoutMatches = matches.filter((m) => m.stageType === "KNOCKOUT");

  if (knockoutMatches.length === 0) {
    return (
      <div className="rounded-2xl border border-white/[.07] bg-[#07171d] p-8 text-center text-xs text-slate-400">
        Nội dung này chưa có nhánh đấu Knock-out.
      </div>
    );
  }

  const roundsMap = new Map<number, MatchWithResultDto[]>();
  for (const m of knockoutMatches) {
    const list = roundsMap.get(m.roundNumber) ?? [];
    list.push(m);
    roundsMap.set(m.roundNumber, list);
  }
  const sortedRounds = Array.from(roundsMap.entries()).sort((a, b) => a[0] - b[0]);
  const maxRound = sortedRounds[sortedRounds.length - 1]?.[0] ?? 1;

  return (
    <div className="overflow-x-auto rounded-2xl border border-white/[.07] bg-[#07171d] p-6">
      <div
        className="bracket"
        style={{
          minWidth: `${Math.max(1, sortedRounds.length) * 240}px`,
          gridTemplateColumns: `repeat(${sortedRounds.length}, minmax(220px, 1fr))`,
        }}
      >
        {sortedRounds.map(([roundNum, roundMatches]) => {
          const ordered = [...roundMatches].sort((a, b) => a.matchOrder - b.matchOrder);
          const title = roundTitle(roundNum, maxRound, ordered.length);
          return (
            <div className="bracket-col" key={roundNum}>
              <p className="text-[10px] font-bold uppercase tracking-wider text-slate-400">
                {title} ({ordered.length})
              </p>
              {ordered.map((m) => {
                const isConfirmed = m.resultStatus === "CONFIRMED";
                const aWon = isConfirmed && m.winnerTeamId != null && m.winnerTeamId === m.teamAId;
                const bWon = isConfirmed && m.winnerTeamId != null && m.winnerTeamId === m.teamBId;
                const clickable =
                  Boolean(onSelectMatch) &&
                  !m.bye &&
                  m.teamAId != null &&
                  m.teamBId != null &&
                  !isConfirmed;

                return (
                  <div
                    key={m.matchId}
                    onClick={() => clickable && onSelectMatch?.(m)}
                    className={`bracket-match ${clickable ? "cursor-pointer transition hover:border-cyan-400/50" : ""}`}
                  >
                    <div className="flex items-center justify-between border-b border-white/[.05] bg-white/[.02] px-3 py-1.5 text-[9px] font-bold uppercase tracking-wider text-slate-500">
                      <span>{m.matchCode}</span>
                      {m.bye ? (
                        <span className="text-amber-300">BYE</span>
                      ) : isConfirmed ? (
                        <span className="inline-flex items-center gap-1 text-emerald-400">
                          <CheckCircle2 className="size-3" /> Đã xác nhận
                        </span>
                      ) : m.resultStatus === "DRAFT" ? (
                        <span className="text-amber-300">Nháp</span>
                      ) : (
                        <span>{m.matchStatus}</span>
                      )}
                    </div>

                    <div
                      className={`flex items-center justify-between border-b border-white/[.06] px-3 py-2 text-[11px] ${
                        aWon ? "bg-emerald-500/10 font-bold text-emerald-300" : ""
                      }`}
                    >
                      <span
                        className={`flex items-center gap-1.5 truncate ${
                          m.teamAId == null ? "italic text-slate-500" : aWon ? "text-emerald-200" : "text-slate-200"
                        }`}
                      >
                        {aWon && <Trophy className="size-3 shrink-0 text-amber-400" />}
                        {m.teamAName}
                      </span>
                      <b className="ml-2 text-cyan-400">
                        {m.scoreA != null ? m.scoreA : "—"}
                        {m.penaltyScoreA != null ? ` (${m.penaltyScoreA})` : ""}
                      </b>
                    </div>

                    <div
                      className={`flex items-center justify-between px-3 py-2 text-[11px] ${
                        bWon ? "bg-emerald-500/10 font-bold text-emerald-300" : ""
                      }`}
                    >
                      <span
                        className={`flex items-center gap-1.5 truncate ${
                          m.teamBId == null ? "italic text-slate-500" : bWon ? "text-emerald-200" : "text-slate-200"
                        }`}
                      >
                        {bWon && <Trophy className="size-3 shrink-0 text-amber-400" />}
                        {m.teamBName}
                      </span>
                      <b className="ml-2 text-cyan-400">
                        {m.scoreB != null ? m.scoreB : "—"}
                        {m.penaltyScoreB != null ? ` (${m.penaltyScoreB})` : ""}
                      </b>
                    </div>
                  </div>
                );
              })}
            </div>
          );
        })}
      </div>
    </div>
  );
}
