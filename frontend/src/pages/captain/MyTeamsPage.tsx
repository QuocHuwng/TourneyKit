import axios from "axios";
import { useEffect, useState } from "react";
import { Link } from "react-router-dom";
import {
  AlertCircle,
  CheckCircle2,
  Clock,
  Loader2,
  LogIn,
  Plus,
  UserPlus,
  Users,
  XCircle,
} from "lucide-react";
import {
  addPlayerToTeamApi,
  type BackendTeam,
  getMyTeamsApi,
} from "@/features/registration/registrationApi";
import { useAuthStore } from "@/stores/authStore";

export function MyTeamsPage() {
  const { user, isAuthenticated } = useAuthStore();
  const [teams, setTeams] = useState<BackendTeam[]>([]);
  const [loading, setLoading] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [newPlayerByTeam, setNewPlayerByTeam] = useState<Record<number, string>>({});

  useEffect(() => {
    if (!isAuthenticated) {
      setTeams([]);
      return;
    }
    let mounted = true;
    setLoading(true);
    setError(null);
    getMyTeamsApi()
      .then((list) => {
        if (mounted) setTeams(list);
      })
      .catch(() => {
        if (mounted) setError("Không thể tải danh sách đội của bạn từ Backend.");
      })
      .finally(() => {
        if (mounted) setLoading(false);
      });
    return () => {
      mounted = false;
    };
  }, [isAuthenticated]);

  const handleQuickAddPlayer = async (teamId: number) => {
    const name = (newPlayerByTeam[teamId] || "").trim();
    if (!name) return;
    try {
      const updated = await addPlayerToTeamApi(teamId, {
        fullName: name,
        position: "Thành viên",
      });
      setTeams((prev) => prev.map((t) => (t.id === teamId ? updated : t)));
      setNewPlayerByTeam((prev) => ({ ...prev, [teamId]: "" }));
    } catch (err) {
      if (axios.isAxiosError(err)) {
        const msg = (err.response?.data as { message?: string } | undefined)?.message;
        setError(msg || "Không thể thêm thành viên.");
      }
    }
  };

  if (!isAuthenticated) {
    return (
      <main className="mx-auto max-w-2xl px-5 py-16 text-center">
        <div className="rounded-2xl border border-white/[.08] bg-[#091a21] p-10">
          <Users className="mx-auto size-10 text-cyan-400" />
          <h1 className="mt-4 text-2xl font-extrabold text-white">Đăng nhập để xem đội của bạn</h1>
          <p className="mt-2 text-xs text-slate-400">
            Đăng nhập để theo dõi trạng thái duyệt đội và cập nhật danh sách thành viên.
          </p>
          <div className="mt-6 flex justify-center gap-3">
            <Link
              to="/login"
              className="inline-flex items-center gap-2 rounded-xl bg-cyan-600 px-5 py-2.5 text-xs font-bold text-white hover:bg-cyan-500"
            >
              <LogIn className="size-4" /> Đăng nhập
            </Link>
          </div>
        </div>
      </main>
    );
  }

  return (
    <main className="mx-auto max-w-[1280px] px-5 py-10 lg:px-10">
      <section className="mb-8 flex flex-col justify-between gap-5 rounded-2xl border border-white/[.08] bg-[#091a21] p-6 md:flex-row md:items-center">
        <div className="flex items-center gap-4">
          <div className="flex size-14 items-center justify-center rounded-2xl bg-gradient-to-br from-cyan-400 to-teal-500 text-lg font-extrabold text-slate-950">
            {user?.initials || "TK"}
          </div>
          <div>
            <h1 className="text-xl font-extrabold text-white">{user?.fullName}</h1>
            <p className="text-xs text-slate-400">{user?.email}</p>
          </div>
        </div>

        <Link
          to="/join/NEW"
          className="inline-flex items-center justify-center gap-2 rounded-xl bg-cyan-600 px-5 py-3 text-xs font-bold text-white hover:bg-cyan-500"
        >
          <UserPlus className="size-4" /> Đăng ký đội bằng mã mời
        </Link>
      </section>

      <div className="mb-4">
        <p className="text-[10px] font-extrabold uppercase tracking-[.16em] text-cyan-400">
          Cổng Đội trưởng & Hồ sơ thành viên
        </p>
        <h2 className="mt-1 text-2xl font-extrabold text-white">Đội của tôi ({teams.length})</h2>
      </div>

      {error && (
        <div className="mb-5 flex items-center gap-2 rounded-xl border border-rose-500/35 bg-rose-500/10 p-4 text-xs text-rose-200">
          <AlertCircle className="size-4 shrink-0 text-rose-400" />
          {error}
        </div>
      )}

      {loading ? (
        <div className="flex min-h-48 items-center justify-center gap-2 text-sm text-slate-400">
          <Loader2 className="size-5 animate-spin text-cyan-400" /> Đang tải danh sách đội...
        </div>
      ) : teams.length === 0 ? (
        <div className="flex min-h-64 flex-col items-center justify-center rounded-2xl border border-dashed border-white/10 bg-[#091a21]/60 p-10 text-center">
          <span className="flex size-14 items-center justify-center rounded-2xl bg-cyan-500/10 text-cyan-400">
            <Users className="size-7" />
          </span>
          <h3 className="mt-4 text-lg font-extrabold text-white">Bạn chưa đăng ký đội nào</h3>
          <p className="mt-1.5 max-w-md text-xs text-slate-400">
            Khi Ban tổ chức gửi mã mời giải đấu, bạn có thể nhập mã mời để đăng ký tên đội và danh sách thành viên tại đây.
          </p>
          <Link
            to="/join/NEW"
            className="mt-6 inline-flex items-center gap-2 rounded-xl bg-cyan-600 px-5 py-3 text-xs font-bold text-white hover:bg-cyan-500"
          >
            <UserPlus className="size-4" /> Nhập mã mời đăng ký đội
          </Link>
        </div>
      ) : (
        <div className="grid gap-5 lg:grid-cols-2">
          {teams.map((team) => (
            <div
              key={team.id}
              className="rounded-2xl border border-white/[.08] bg-[#091a21] p-6"
            >
              <div className="flex flex-wrap items-start justify-between gap-3">
                <div>
                  <div className="flex items-center gap-2">
                    <h3 className="text-lg font-extrabold text-white">{team.name}</h3>
                    {team.registrationStatus === "APPROVED" && (
                      <span className="inline-flex items-center gap-1 rounded-full bg-emerald-400/15 px-2.5 py-0.5 text-[10px] font-bold text-emerald-300">
                        <CheckCircle2 className="size-3" /> Đã duyệt
                      </span>
                    )}
                    {team.registrationStatus === "PENDING" && (
                      <span className="inline-flex items-center gap-1 rounded-full bg-amber-400/15 px-2.5 py-0.5 text-[10px] font-bold text-amber-300">
                        <Clock className="size-3" /> Chờ BTC duyệt
                      </span>
                    )}
                    {team.registrationStatus === "REJECTED" && (
                      <span className="inline-flex items-center gap-1 rounded-full bg-rose-400/15 px-2.5 py-0.5 text-[10px] font-bold text-rose-300">
                        <XCircle className="size-3" /> Bị từ chối
                      </span>
                    )}
                  </div>
                  <p className="mt-1 text-xs text-slate-400">
                    Đội trưởng: {team.captainName} · {team.captainEmail}
                  </p>
                </div>
              </div>

              <div className="mt-5 border-t border-white/[.06] pt-4">
                <p className="mb-2.5 flex items-center gap-1.5 text-xs font-bold text-slate-300">
                  <Users className="size-3.5 text-cyan-400" /> Danh sách thành viên ({team.players.length})
                </p>
                <div className="space-y-1.5">
                  {team.players.map((p) => (
                    <div
                      key={p.id}
                      className="flex items-center justify-between rounded-lg bg-black/20 px-3 py-2 text-xs"
                    >
                      <span className="text-slate-200">{p.fullName}</span>
                      <span className="text-slate-500">
                        {p.jerseyNumber ? `#${p.jerseyNumber}` : ""} {p.position || ""}
                      </span>
                    </div>
                  ))}
                </div>

                <div className="mt-3 flex gap-2">
                  <input
                    value={newPlayerByTeam[team.id] || ""}
                    onChange={(e) =>
                      setNewPlayerByTeam((prev) => ({ ...prev, [team.id]: e.target.value }))
                    }
                    placeholder="Thêm tên thành viên mới..."
                    className="h-9 flex-1 rounded-lg border border-white/10 bg-[#041015] px-3 text-xs text-white outline-none focus:border-cyan-500/60"
                  />
                  <button
                    type="button"
                    onClick={() => handleQuickAddPlayer(team.id)}
                    className="inline-flex items-center gap-1 rounded-lg border border-cyan-500/30 bg-cyan-500/15 px-3 text-xs font-bold text-cyan-200 hover:bg-cyan-500/25"
                  >
                    <Plus className="size-3.5" /> Thêm
                  </button>
                </div>
              </div>
            </div>
          ))}
        </div>
      )}
    </main>
  );
}
