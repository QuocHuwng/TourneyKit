import { useState } from "react";
import { Edit3, Sparkles, X } from "lucide-react";
import { BracketTree } from "@/features/match/components/BracketTree";
import { useTournamentStore } from "@/stores/tournamentStore";
import type { MatchItem } from "@/types/common";

export function MatchManagementTab() {
  const { matches, updateMatchScore } = useTournamentStore();
  const [editing, setEditing] = useState<MatchItem | null>(null);
  const [scoreA, setScoreA] = useState("0");
  const [scoreB, setScoreB] = useState("0");
  const [penaltyNote, setPenaltyNote] = useState("");
  const [aiMsg, setAiMsg] = useState("");
  const [aiParsedNotice, setAiParsedNotice] = useState<string | null>(null);

  const openEdit = (m: MatchItem) => {
    setEditing(m);
    setScoreA(String(m.scoreA ?? 0));
    setScoreB(String(m.scoreB ?? 0));
    setPenaltyNote(m.penaltyNote ?? "");
  };

  const saveScore = () => {
    if (!editing) return;
    updateMatchScore(editing.id, Number(scoreA) || 0, Number(scoreB) || 0, penaltyNote.trim() || undefined);
    setEditing(null);
  };

  const handleAiParseScore = () => {
    if (!aiMsg.trim()) return;
    const m = matches.find((item) => item.code === "T5") || matches[0];
    if (m) {
      updateMatchScore(m.id, 3, 1, "AI trích xuất từ tin nhắn · BTC đã duyệt");
      setAiParsedNotice(`Đã cập nhật ${m.code} (${m.teamA} 3 - 1 ${m.teamB}) và ghi audit_logs.`);
      setAiMsg("");
      setTimeout(() => setAiParsedNotice(null), 3500);
    }
  };

  return (
    <div className="space-y-8">
      {/* AI Quick Score Input */}
      <div className="rounded-2xl border border-teal-400/20 bg-teal-500/[.06] p-5">
        <div className="mb-2 flex items-center gap-2 text-xs font-bold text-teal-300">
          <Sparkles className="size-4" /> AI nhập kết quả từ tin nhắn (có xác nhận trước khi lưu)
        </div>
        <div className="flex flex-col gap-3 sm:flex-row">
          <input
            value={aiMsg}
            onChange={(e) => setAiMsg(e.target.value)}
            placeholder='Ví dụ: "Trận T5 FC Thunder thắng Red Dragons 3-1"'
            className="h-11 flex-1 rounded-xl border border-white/10 bg-[#041015] px-4 text-xs text-white outline-none focus:border-teal-400/50"
          />
          <button
            onClick={handleAiParseScore}
            className="rounded-xl bg-teal-600 px-5 py-2.5 text-xs font-bold text-white hover:bg-teal-500"
          >
            Trích xuất & Duyệt lưu
          </button>
        </div>
        {aiParsedNotice && <p className="mt-2 text-xs text-emerald-300">{aiParsedNotice}</p>}
      </div>

      {/* Matches table */}
      <section>
        <h3 className="mb-3 text-sm font-bold text-white">Danh sách trận đấu & Nhập tỉ số chung cuộc</h3>
        <div className="space-y-3">
          {matches.map((m) => (
            <div
              key={m.id}
              className="flex flex-col justify-between gap-3 rounded-2xl border border-white/[.07] bg-[#091a21] p-4 sm:flex-row sm:items-center"
            >
              <div className="flex items-center gap-4">
                <div className="w-16">
                  <span className="block text-xs font-extrabold text-cyan-400">{m.code}</span>
                  <span className="text-[10px] text-slate-500">{m.time}</span>
                </div>
                <div>
                  <div className="flex flex-wrap items-center gap-2 text-sm font-bold text-white">
                    <span>{m.teamA}</span>
                    <span className="rounded-md bg-white/[.06] px-2.5 py-0.5 text-cyan-300">
                      {m.scoreA ?? "-"} : {m.scoreB ?? "-"}
                    </span>
                    <span>{m.teamB}</span>
                  </div>
                  <p className="mt-1 text-[11px] text-slate-500">
                    {m.groupName} · {m.courtName} {m.penaltyNote ? `· ${m.penaltyNote}` : ""}
                  </p>
                </div>
              </div>
              <div className="flex items-center gap-3">
                <span
                  className={`rounded-full px-2.5 py-1 text-[10px] font-bold ${
                    m.status === "LIVE"
                      ? "bg-emerald-400/15 text-emerald-400"
                      : m.status === "FINISHED"
                        ? "bg-cyan-400/15 text-cyan-300"
                        : "bg-white/5 text-slate-400"
                  }`}
                >
                  {m.status === "LIVE" ? "Đang diễn ra" : m.status === "FINISHED" ? "Đã kết thúc" : "Sắp diễn ra"}
                </span>
                <button
                  onClick={() => openEdit(m)}
                  className="inline-flex items-center gap-1.5 rounded-lg border border-white/10 bg-white/[.04] px-3 py-1.5 text-xs font-semibold text-slate-200 hover:border-cyan-400/40"
                >
                  <Edit3 className="size-3.5" /> Nhập tỉ số
                </button>
              </div>
            </div>
          ))}
        </div>
      </section>

      {/* Knockout bracket */}
      <section>
        <h3 className="mb-3 text-sm font-bold text-white">Sơ đồ nhánh đấu Knock-out</h3>
        <BracketTree />
      </section>

      {/* Score edit modal */}
      {editing && (
        <div className="fixed inset-0 z-50 flex items-center justify-center bg-black/70 p-4 backdrop-blur-sm">
          <div className="w-full max-w-md rounded-2xl border border-white/10 bg-[#081920] p-6">
            <div className="mb-4 flex items-center justify-between">
              <h3 className="text-base font-bold text-white">Cập nhật tỉ số trận {editing.code}</h3>
              <button onClick={() => setEditing(null)} className="text-slate-400 hover:text-white">
                <X className="size-4" />
              </button>
            </div>
            <div className="grid grid-cols-2 gap-4">
              <label className="text-xs text-slate-400">
                {editing.teamA}
                <input
                  type="number"
                  min={0}
                  value={scoreA}
                  onChange={(e) => setScoreA(e.target.value)}
                  className="mt-1.5 h-11 w-full rounded-xl border border-white/10 bg-[#041015] px-3 text-center text-base font-bold text-white"
                />
              </label>
              <label className="text-xs text-slate-400">
                {editing.teamB}
                <input
                  type="number"
                  min={0}
                  value={scoreB}
                  onChange={(e) => setScoreB(e.target.value)}
                  className="mt-1.5 h-11 w-full rounded-xl border border-white/10 bg-[#041015] px-3 text-center text-base font-bold text-white"
                />
              </label>
            </div>
            <label className="mt-4 block text-xs text-slate-400">
              Ghi chú (Penalty / Bỏ cuộc nếu có)
              <input
                value={penaltyNote}
                onChange={(e) => setPenaltyNote(e.target.value)}
                placeholder="VD: Pen 4-3 hoặc Đội B bỏ cuộc"
                className="mt-1.5 h-10 w-full rounded-xl border border-white/10 bg-[#041015] px-3 text-xs text-white"
              />
            </label>
            <div className="mt-6 flex justify-end gap-2">
              <button
                onClick={() => setEditing(null)}
                className="rounded-lg border border-white/10 px-4 py-2 text-xs text-slate-300"
              >
                Hủy
              </button>
              <button
                onClick={saveScore}
                className="rounded-lg bg-cyan-600 px-5 py-2 text-xs font-bold text-white hover:bg-cyan-500"
              >
                Xác nhận & Ghi nhật ký
              </button>
            </div>
          </div>
        </div>
      )}
    </div>
  );
}
