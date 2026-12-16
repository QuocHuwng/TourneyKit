import { useEffect, useState } from "react";
import { Link } from "react-router-dom";
import {
  AlertCircle,
  Check,
  Copy,
  ExternalLink,
  Eye,
  EyeOff,
  Loader2,
  LogIn,
  Plus,
  Settings,
  Trophy,
} from "lucide-react";
import { StatusPill } from "@/components/ui/StatusPill";
import { FORMAT_LABELS, SPORT_MARKS } from "@/constants/sports";
import {
  type BackendTournament,
  getMyTournamentsApi,
  mapBackendStatusLabel,
} from "@/features/tournament/tournamentApi";
import { useAuthStore } from "@/stores/authStore";
import type { SportType } from "@/types/common";

export function MyTournamentsPage() {
  const { isAuthenticated } = useAuthStore();
  const [tournaments, setTournaments] = useState<BackendTournament[]>([]);
  const [loading, setLoading] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [copiedId, setCopiedId] = useState<number | null>(null);

  useEffect(() => {
    if (!isAuthenticated) {
      setTournaments([]);
      return;
    }
    let mounted = true;
    setLoading(true);
    setError(null);
    getMyTournamentsApi()
      .then((list) => {
        if (mounted) setTournaments(list);
      })
      .catch(() => {
        if (mounted) {
          setError("Không thể tải danh sách giải đấu. Hãy kiểm tra Backend (:8080) đang chạy.");
        }
      })
      .finally(() => {
        if (mounted) setLoading(false);
      });
    return () => {
      mounted = false;
    };
  }, [isAuthenticated]);

  const copyPublicLink = (id: number, code: string) => {
    navigator.clipboard?.writeText(`${window.location.origin}/t/${code}`);
    setCopiedId(id);
    setTimeout(() => setCopiedId(null), 1600);
  };

  if (!isAuthenticated) {
    return (
      <main className="mx-auto max-w-2xl px-5 py-16 text-center">
        <div className="rounded-2xl border border-white/[.08] bg-[#091a21] p-10">
          <Trophy className="mx-auto size-10 text-cyan-400" />
          <h1 className="mt-4 text-2xl font-extrabold text-white">Đăng nhập để quản lý giải đấu</h1>
          <p className="mt-2 text-xs text-slate-400">
            Vui lòng đăng nhập hoặc đăng ký tài khoản để tạo giải mới và theo dõi các giải bạn đang tổ chức.
          </p>
          <div className="mt-6 flex justify-center gap-3">
            <Link
              to="/login"
              className="inline-flex items-center gap-2 rounded-xl bg-cyan-600 px-5 py-2.5 text-xs font-bold text-white hover:bg-cyan-500"
            >
              <LogIn className="size-4" /> Đăng nhập
            </Link>
            <Link
              to="/register"
              className="rounded-xl border border-white/10 px-5 py-2.5 text-xs font-semibold text-slate-200 hover:border-cyan-400/40"
            >
              Đăng ký mới
            </Link>
          </div>
        </div>
      </main>
    );
  }

  return (
    <main className="mx-auto max-w-[1460px] px-5 py-10 lg:px-10">
      <div className="mb-8 flex flex-col justify-between gap-4 sm:flex-row sm:items-end">
        <div>
          <p className="mb-1.5 text-[11px] font-extrabold uppercase tracking-[.16em] text-cyan-400">
            Dashboard Ban tổ chức
          </p>
          <h1 className="text-3xl font-extrabold tracking-tight text-white">Giải của tôi</h1>
          <p className="mt-1 text-sm text-slate-400">
            Quản lý các giải đấu do bạn tạo (cả Công khai và Nội bộ chỉ xem qua link).
          </p>
        </div>
        <Link
          to="/tournaments/new"
          className="inline-flex items-center justify-center gap-2 rounded-xl bg-cyan-600 px-5 py-3 text-sm font-bold text-white shadow-lg shadow-cyan-950 hover:bg-cyan-500"
        >
          <Plus className="size-4" /> Tạo giải đấu mới
        </Link>
      </div>

      {error && (
        <div className="mb-6 flex items-center gap-2 rounded-xl border border-rose-500/35 bg-rose-500/10 p-4 text-xs text-rose-200">
          <AlertCircle className="size-4 shrink-0 text-rose-400" />
          {error}
        </div>
      )}

      {loading ? (
        <div className="flex min-h-56 items-center justify-center gap-2 text-sm text-slate-400">
          <Loader2 className="size-5 animate-spin text-cyan-400" /> Đang tải giải đấu của bạn...
        </div>
      ) : tournaments.length === 0 ? (
        <div className="flex min-h-72 flex-col items-center justify-center rounded-2xl border border-dashed border-white/10 bg-[#091a21]/60 p-10 text-center">
          <span className="flex size-14 items-center justify-center rounded-2xl bg-cyan-500/10 text-cyan-400">
            <Trophy className="size-7" />
          </span>
          <h2 className="mt-4 text-lg font-extrabold text-white">Bạn chưa tạo giải đấu nào</h2>
          <p className="mt-1.5 max-w-md text-xs text-slate-400">
            Bắt đầu tạo giải đấu đầu tiên của bạn để nhận mã mời đăng ký đội, bốc thăm hạt giống và xếp lịch tự động.
          </p>
          <Link
            to="/tournaments/new"
            className="mt-6 inline-flex items-center gap-2 rounded-xl bg-cyan-600 px-5 py-3 text-xs font-bold text-white hover:bg-cyan-500"
          >
            <Plus className="size-4" /> Tạo giải đấu đầu tiên
          </Link>
        </div>
      ) : (
        <div className="space-y-4">
          {tournaments.map((t) => {
            const sportMark = SPORT_MARKS[t.sport as SportType] || "★";
            const statusLabel = mapBackendStatusLabel(t.status);
            return (
              <div
                key={t.id}
                className="flex flex-col justify-between gap-4 rounded-2xl border border-white/[.08] bg-[#091a21] p-5 lg:flex-row lg:items-center"
              >
                <div>
                  <div className="mb-2 flex flex-wrap items-center gap-2">
                    <span className="text-xs font-bold text-slate-300">
                      {sportMark} {t.sport}
                    </span>
                    <StatusPill status={statusLabel} />
                    {t.visibility === "INTERNAL" ? (
                      <span className="inline-flex items-center gap-1 rounded-full border border-amber-400/25 bg-amber-400/10 px-2.5 py-0.5 text-[10px] font-bold text-amber-300">
                        <EyeOff className="size-3" /> Nội bộ (chỉ xem qua link)
                      </span>
                    ) : (
                      <span className="inline-flex items-center gap-1 rounded-full border border-emerald-400/20 bg-emerald-400/10 px-2.5 py-0.5 text-[10px] font-bold text-emerald-300">
                        <Eye className="size-3" /> Công khai trên trang chủ
                      </span>
                    )}
                    <span className="rounded-md border border-cyan-500/25 bg-cyan-500/10 px-2 py-0.5 font-mono text-[10px] font-bold text-cyan-300">
                      Mã mời: {t.inviteCode}
                    </span>
                  </div>
                  <h2 className="text-lg font-extrabold text-white">{t.title}</h2>
                  <p className="mt-1 text-xs text-slate-400">
                    {FORMAT_LABELS[t.format]} · {t.venueAddress || "Chưa cập nhật địa điểm"} · {t.venues.length} sân
                  </p>
                </div>

                <div className="flex flex-wrap items-center gap-2.5">
                  <button
                    onClick={() => copyPublicLink(t.id, t.code)}
                    className="inline-flex items-center gap-1.5 rounded-xl border border-white/10 bg-white/[.04] px-3.5 py-2.5 text-xs font-semibold text-slate-200 hover:border-cyan-400/40"
                  >
                    {copiedId === t.id ? (
                      <Check className="size-3.5 text-emerald-400" />
                    ) : (
                      <Copy className="size-3.5" />
                    )}
                    {copiedId === t.id ? "Đã copy /t/..." : `Copy /t/${t.code}`}
                  </button>
                  <Link
                    to={`/t/${t.code}`}
                    className="inline-flex items-center gap-1.5 rounded-xl border border-white/10 bg-white/[.04] px-3.5 py-2.5 text-xs font-semibold text-slate-200 hover:border-cyan-400/40"
                  >
                    <ExternalLink className="size-3.5" /> Trang khán giả
                  </Link>
                  <Link
                    to={`/organizer/tournaments/${t.id}`}
                    className="inline-flex items-center gap-1.5 rounded-xl bg-cyan-600 px-4 py-2.5 text-xs font-bold text-white hover:bg-cyan-500"
                  >
                    <Settings className="size-3.5" /> Mở Workspace BTC
                  </Link>
                </div>
              </div>
            );
          })}
        </div>
      )}
    </main>
  );
}
