import { useEffect, useState } from "react";
import { Link, useParams } from "react-router-dom";
import {
  ArrowLeft,
  Calendar,
  EyeOff,
  Loader2,
  MapPin,
  Settings,
  Sparkles,
} from "lucide-react";
import { SectionTitle } from "@/components/common/SectionTitle";
import { Logo } from "@/components/ui/Logo";
import { StatusPill } from "@/components/ui/StatusPill";
import { SPORT_MARKS } from "@/constants/sports";
import { AiAssistantDrawer } from "@/features/ai/components/AiAssistantDrawer";
import { BracketTree } from "@/features/match/components/BracketTree";
import {
  type BackendTournament,
  getPublicTournamentByCodeApi,
  mapBackendStatusLabel,
} from "@/features/tournament/tournamentApi";
import type { SportType } from "@/types/common";

const TABS = ["Lịch đấu", "Bảng xếp hạng", "Nhánh đấu", "Đội"] as const;

export function PublicTournamentPage() {
  const { code } = useParams();
  const [tournament, setTournament] = useState<BackendTournament | null>(null);
  const [loading, setLoading] = useState(true);
  const [activeTab, setActiveTab] = useState<(typeof TABS)[number]>("Lịch đấu");
  const [chatOpen, setChatOpen] = useState(false);

  useEffect(() => {
    if (!code) return;
    let active = true;
    setLoading(true);
    getPublicTournamentByCodeApi(code)
      .then((bt) => {
        if (active) setTournament(bt);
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

  const sportMark = SPORT_MARKS[tournament.sport as SportType] || "★";
  const statusLabel = mapBackendStatusLabel(tournament.status);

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
            <Link
              to={`/organizer/tournaments/${tournament.id}`}
              className="inline-flex items-center gap-1.5 rounded-lg border border-white/10 px-3 py-2 text-xs font-semibold text-slate-300 hover:border-cyan-400/40 hover:text-white"
            >
              <Settings className="size-3.5" /> Workspace BTC
            </Link>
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
            backgroundImage:
              "linear-gradient(90deg,#080d15 30%,rgba(8,13,21,.7)),url('/images/sports/stadium-night.png')",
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
          <div className="mt-4 flex flex-wrap gap-x-6 gap-y-2 text-xs text-slate-300">
            <span className="flex items-center gap-2">
              <Calendar className="size-4 text-cyan-400" />{" "}
              {tournament.startDate ? `${tournament.startDate} — ${tournament.endDate || ""}` : "Đang mở đăng ký"}
            </span>
            <span className="flex items-center gap-2">
              <MapPin className="size-4 text-cyan-400" /> {tournament.venueAddress || "Sân thi đấu nội bộ"}
            </span>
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
        {activeTab === "Lịch đấu" && (
          <div>
            <SectionTitle eyebrow="Lịch thi đấu" title="Lịch thi đấu chính thức" />
            <div className="rounded-2xl border border-dashed border-white/10 bg-[#091a21]/60 p-8 text-center text-xs text-slate-400">
              Giải đấu hiện đang ở trạng thái <b className="text-white">{statusLabel}</b>. Lịch thi đấu sẽ hiển thị sau khi Ban tổ chức hoàn tất bốc thăm và xếp lịch.
            </div>
          </div>
        )}

        {activeTab === "Bảng xếp hạng" && (
          <div>
            <SectionTitle eyebrow="Vòng bảng" title="Bảng xếp hạng" />
            <div className="rounded-2xl border border-dashed border-white/10 bg-[#091a21]/60 p-8 text-center text-xs text-slate-400">
              Chưa có kết quả trận đấu để tính bảng xếp hạng.
            </div>
          </div>
        )}

        {activeTab === "Nhánh đấu" && (
          <div>
            <SectionTitle eyebrow="Vòng loại trực tiếp" title="Sơ đồ nhánh đấu" />
            <BracketTree />
          </div>
        )}

        {activeTab === "Đội" && (
          <div>
            <SectionTitle eyebrow="Đăng ký đội" title="Danh sách đội tham dự" />
            <div className="rounded-2xl border border-white/[.07] bg-[#091a21] p-6 text-xs text-slate-300">
              Mã mời tham gia giải:{" "}
              <span className="rounded bg-cyan-500/15 px-2 py-0.5 font-mono font-bold text-cyan-300">
                {tournament.inviteCode}
              </span>{" "}
              ·{" "}
              <Link to={`/join/${tournament.inviteCode}`} className="font-bold text-cyan-400 hover:underline">
                Đăng ký đội ngay →
              </Link>
            </div>
          </div>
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
      />
    </div>
  );
}
