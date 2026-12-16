import { useEffect, useState } from "react";
import { Link } from "react-router-dom";
import { ArrowRight, Calendar, Loader2, MapPin, Plus, Search, Trophy } from "lucide-react";
import { Select } from "@/components/ui/Select";
import { SportVisual } from "@/components/ui/SportVisual";
import { StatusPill } from "@/components/ui/StatusPill";
import { SPORT_MARKS, SPORT_OPTIONS, SPORT_VISUAL_MAP } from "@/constants/sports";
import {
  type BackendTournament,
  getPublicTournamentsApi,
  mapBackendStatusLabel,
} from "@/features/tournament/tournamentApi";
import type { SportType } from "@/types/common";

const STATUS_PARAM_MAP: Record<string, string | undefined> = {
  "Tất cả trạng thái": undefined,
  "Sắp diễn ra": "UPCOMING",
  "Đang diễn ra": "IN_PROGRESS",
  "Kết thúc": "COMPLETED",
};

export function HomePage() {
  const [query, setQuery] = useState("");
  const [statusFilter, setStatusFilter] = useState("Tất cả trạng thái");
  const [sportFilter, setSportFilter] = useState("Tất cả môn");
  const [tournaments, setTournaments] = useState<BackendTournament[]>([]);
  const [loading, setLoading] = useState(true);

  useEffect(() => {
    let active = true;
    setLoading(true);
    getPublicTournamentsApi({
      q: query.trim() || undefined,
      status: STATUS_PARAM_MAP[statusFilter],
      sport: sportFilter.startsWith("Tất cả") ? undefined : sportFilter,
    })
      .then((list) => {
        if (active) setTournaments(list);
      })
      .catch(() => {
        if (active) setTournaments([]);
      })
      .finally(() => {
        if (active) setLoading(false);
      });
    return () => {
      active = false;
    };
  }, [query, statusFilter, sportFilter]);

  return (
    <main>
      <section className="relative overflow-hidden border-b border-white/[.06]">
        <div className="pointer-events-none absolute inset-0 bg-[radial-gradient(circle_at_75%_-10%,rgba(6,182,212,.18),transparent_42%)]" />
        <div className="relative mx-auto max-w-[1460px] px-5 py-12 lg:px-10 lg:py-16">
          <div className="mb-9 max-w-2xl">
            <div className="mb-4 flex items-center gap-2 text-[11px] font-extrabold uppercase tracking-[.18em] text-cyan-400">
              <span className="h-px w-8 bg-cyan-500" /> Thi đấu. Kết nối. Minh bạch cùng AI.
            </div>
            <h1 className="text-4xl font-extrabold tracking-[-.045em] text-white sm:text-5xl">
              Tìm sân chơi của bạn.
            </h1>
            <p className="mt-4 max-w-xl text-base leading-7 text-slate-400">
              Khám phá các giải đấu thể thao & eSports công khai — tự động xếp lịch, bốc thăm hạt giống minh bạch và tra cứu nhanh bằng trợ lý AI.
            </p>
          </div>

          <div className="flex flex-col gap-3 rounded-2xl border border-white/[.08] bg-white/[.035] p-3 shadow-2xl shadow-black/20 md:flex-row">
            <label className="relative flex min-w-0 flex-1 items-center">
              <Search className="absolute left-4 size-5 text-slate-500" />
              <input
                value={query}
                onChange={(e) => setQuery(e.target.value)}
                placeholder="Tìm kiếm giải đấu hoặc địa điểm..."
                className="h-12 w-full rounded-xl border border-white/[.07] bg-[#081820] pl-12 pr-4 text-sm text-white outline-none placeholder:text-slate-600 focus:border-cyan-500/60"
              />
            </label>
            <Select
              value={statusFilter}
              onChange={setStatusFilter}
              options={["Tất cả trạng thái", "Sắp diễn ra", "Đang diễn ra", "Kết thúc"]}
            />
            <Select
              value={sportFilter}
              onChange={setSportFilter}
              options={["Tất cả môn", ...SPORT_OPTIONS]}
            />
          </div>
        </div>
      </section>

      <section className="mx-auto max-w-[1460px] px-5 py-9 lg:px-10 lg:py-12">
        <div className="mb-6 flex items-end justify-between">
          <div>
            <h2 className="text-xl font-bold tracking-tight text-white">Giải đấu công khai</h2>
            <p className="mt-1 text-sm text-slate-500">
              {tournaments.length} giải đấu phù hợp (giải Nội bộ chỉ hiển thị qua đường link riêng)
            </p>
          </div>
          <Link
            to="/my-tournaments"
            className="hidden items-center gap-2 text-sm font-semibold text-cyan-400 hover:text-cyan-300 sm:flex"
          >
            Quản lý giải của tôi <ArrowRight className="size-4" />
          </Link>
        </div>

        {loading ? (
          <div className="flex min-h-56 items-center justify-center gap-2 text-sm text-slate-400">
            <Loader2 className="size-5 animate-spin text-cyan-400" /> Đang tải danh sách giải đấu...
          </div>
        ) : tournaments.length > 0 ? (
          <div className="grid gap-5 sm:grid-cols-2 xl:grid-cols-4">
            {tournaments.map((t) => {
              const sportKey = (t.sport as SportType) in SPORT_VISUAL_MAP ? (t.sport as SportType) : "Khác";
              const statusLabel = mapBackendStatusLabel(t.status);
              return (
                <Link
                  key={t.id}
                  to={`/t/${t.code}`}
                  className="group overflow-hidden rounded-2xl border border-white/[.075] bg-[#0b1b22] text-left shadow-[0_15px_40px_rgba(0,0,0,.18)] transition hover:-translate-y-1 hover:border-cyan-500/35"
                >
                  <SportVisual type={SPORT_VISUAL_MAP[sportKey]} />
                  <div className="p-5">
                    <div className="mb-4 flex items-center justify-between gap-2">
                      <span className="text-[11px] font-bold uppercase tracking-[.1em] text-slate-400">
                        {SPORT_MARKS[sportKey]} &nbsp;{t.sport}
                      </span>
                      <StatusPill status={statusLabel} />
                    </div>
                    <h3 className="min-h-12 text-[16px] font-bold leading-6 text-white transition group-hover:text-cyan-400">
                      {t.title}
                    </h3>
                    <div className="mt-4 space-y-2.5 border-t border-white/[.06] pt-4 text-[12px] text-slate-400">
                      <div className="flex items-center gap-2.5">
                        <Calendar className="size-4 shrink-0 text-slate-500" />
                        <span>{t.startDate ? `${t.startDate} — ${t.endDate || ""}` : "Đang mở đăng ký"}</span>
                      </div>
                      <div className="flex items-center gap-2.5">
                        <MapPin className="size-4 shrink-0 text-slate-500" />
                        <span className="truncate">{t.venueAddress || "Sân thi đấu nội bộ"}</span>
                      </div>
                    </div>
                  </div>
                </Link>
              );
            })}
          </div>
        ) : (
          <div className="flex min-h-64 flex-col items-center justify-center rounded-2xl border border-dashed border-white/10 p-8 text-center text-slate-400">
            <Trophy className="mb-3 size-8 text-cyan-400/70" />
            <p className="text-sm font-semibold text-white">Chưa có giải đấu công khai nào.</p>
            <p className="mt-1 text-xs text-slate-500">
              Hãy tạo giải đấu đầu tiên ở chế độ Công khai để hiển thị tại đây.
            </p>
            <Link
              to="/tournaments/new"
              className="mt-5 inline-flex items-center gap-1.5 rounded-xl bg-cyan-600 px-4 py-2.5 text-xs font-bold text-white hover:bg-cyan-500"
            >
              <Plus className="size-4" /> Tạo giải đấu ngay
            </Link>
          </div>
        )}
      </section>
    </main>
  );
}
