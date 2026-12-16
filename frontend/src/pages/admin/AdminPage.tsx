import axios from "axios";
import { useEffect, useState } from "react";
import { Link, Navigate } from "react-router-dom";
import {
  AlertCircle,
  CheckCircle2,
  Eye,
  EyeOff,
  FileClock,
  Loader2,
  Lock,
  RefreshCw,
  Search,
  Shield,
  Sparkles,
  Trophy,
  Unlock,
  Users,
} from "lucide-react";
import {
  type AdminAiUsageItem,
  type AdminAuditLogItem,
  type AdminOverview,
  type AdminTournamentItem,
  type AdminUserItem,
  getAdminAiUsageApi,
  getAdminAuditLogsApi,
  getAdminOverviewApi,
  getAdminTournamentsApi,
  getAdminUsersApi,
  updateAdminTournamentVisibilityApi,
  updateAdminUserStatusApi,
} from "@/features/admin/adminApi";
import { useAuthStore } from "@/stores/authStore";

type AdminTab = "USERS" | "TOURNAMENTS" | "AI" | "AUDIT";

export function AdminPage() {
  const { user, isAuthenticated } = useAuthStore();
  const [tab, setTab] = useState<AdminTab>("USERS");
  const [overview, setOverview] = useState<AdminOverview | null>(null);
  const [users, setUsers] = useState<AdminUserItem[]>([]);
  const [tournaments, setTournaments] = useState<AdminTournamentItem[]>([]);
  const [aiLogs, setAiLogs] = useState<AdminAiUsageItem[]>([]);
  const [auditLogs, setAuditLogs] = useState<AdminAuditLogItem[]>([]);
  const [userQuery, setUserQuery] = useState("");
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState<string | null>(null);

  const loadAll = async () => {
    setLoading(true);
    setError(null);
    try {
      const [ov, u, t, ai, aud] = await Promise.all([
        getAdminOverviewApi(),
        getAdminUsersApi(),
        getAdminTournamentsApi(),
        getAdminAiUsageApi(),
        getAdminAuditLogsApi(),
      ]);
      setOverview(ov);
      setUsers(u);
      setTournaments(t);
      setAiLogs(ai);
      setAuditLogs(aud);
    } catch (err) {
      if (axios.isAxiosError(err)) {
        const msg = (err.response?.data as { message?: string } | undefined)?.message;
        setError(msg || "Không thể tải dữ liệu quản trị từ Backend.");
      } else {
        setError("Có lỗi xảy ra khi tải dữ liệu quản trị.");
      }
    } finally {
      setLoading(false);
    }
  };

  useEffect(() => {
    if (isAuthenticated && user?.systemRole === "ADMIN") {
      void loadAll();
    }
  }, [isAuthenticated, user?.systemRole]);

  if (!isAuthenticated || user?.systemRole !== "ADMIN") {
    return <Navigate to="/403" replace />;
  }

  const toggleUserActive = async (item: AdminUserItem) => {
    setError(null);
    try {
      const updated = await updateAdminUserStatusApi(item.id, !item.active);
      setUsers((prev) => prev.map((u) => (u.id === item.id ? updated : u)));
      void getAdminOverviewApi().then(setOverview);
      void getAdminAuditLogsApi().then(setAuditLogs);
    } catch (err) {
      if (axios.isAxiosError(err)) {
        const msg = (err.response?.data as { message?: string } | undefined)?.message;
        setError(msg || "Không thể cập nhật trạng thái tài khoản.");
      }
    }
  };

  const toggleVisibility = async (item: AdminTournamentItem) => {
    setError(null);
    const nextVis = item.visibility === "PUBLIC" ? "INTERNAL" : "PUBLIC";
    try {
      const updated = await updateAdminTournamentVisibilityApi(item.id, nextVis);
      setTournaments((prev) => prev.map((t) => (t.id === item.id ? updated : t)));
      void getAdminOverviewApi().then(setOverview);
      void getAdminAuditLogsApi().then(setAuditLogs);
    } catch {
      setError("Không thể đổi chế độ hiển thị giải đấu.");
    }
  };

  const filteredUsers = users.filter(
    (u) =>
      u.fullName.toLowerCase().includes(userQuery.toLowerCase()) ||
      u.email.toLowerCase().includes(userQuery.toLowerCase())
  );

  return (
    <main className="mx-auto max-w-[1460px] px-5 py-10 lg:px-10">
      <div className="mb-8 flex flex-col justify-between gap-4 sm:flex-row sm:items-end">
        <div>
          <p className="mb-1.5 inline-flex items-center gap-1.5 text-[11px] font-extrabold uppercase tracking-[.16em] text-amber-400">
            <Shield className="size-3.5" /> Hệ thống quản trị nền tảng
          </p>
          <h1 className="text-3xl font-extrabold tracking-tight text-white">
            Trang Quản Trị (ADMIN)
          </h1>
          <p className="mt-1 text-sm text-slate-400">
            Quản lý tài khoản người dùng, kiểm duyệt giải đấu công khai, giám sát lượt gọi AI và nhật ký hệ thống.
          </p>
        </div>
        <button
          onClick={() => void loadAll()}
          className="inline-flex items-center gap-2 rounded-xl border border-white/10 bg-white/[.04] px-4 py-2.5 text-xs font-bold text-slate-200 hover:border-cyan-400/40"
        >
          <RefreshCw className={`size-3.5 ${loading ? "animate-spin" : ""}`} /> Làm mới dữ liệu
        </button>
      </div>

      {error && (
        <div className="mb-6 flex items-center gap-2 rounded-xl border border-rose-500/35 bg-rose-500/10 p-4 text-xs text-rose-200">
          <AlertCircle className="size-4 shrink-0 text-rose-400" />
          {error}
        </div>
      )}

      {/* KPIs */}
      <div className="mb-8 grid gap-4 sm:grid-cols-2 lg:grid-cols-4">
        {[
          {
            label: "Tài khoản người dùng",
            value: overview ? `${overview.activeUsers} / ${overview.totalUsers}` : "—",
            sub: "Đang hoạt động / Tổng số",
            icon: Users,
            color: "text-cyan-400",
          },
          {
            label: "Giải đấu toàn hệ thống",
            value: overview ? `${overview.publicTournaments} / ${overview.totalTournaments}` : "—",
            sub: "Công khai / Tổng giải",
            icon: Trophy,
            color: "text-emerald-400",
          },
          {
            label: "Lượt gọi AI & Token",
            value: overview ? `${overview.totalAiCalls} lượt` : "—",
            sub: overview ? `${overview.totalAiTokens.toLocaleString()} tokens` : "Chưa có dữ liệu",
            icon: Sparkles,
            color: "text-teal-400",
          },
          {
            label: "Nhật ký kiểm toán",
            value: overview ? `${overview.totalAuditLogs}` : "—",
            sub: "Bản ghi audit_logs",
            icon: FileClock,
            color: "text-amber-400",
          },
        ].map((kpi) => {
          const IconComp = kpi.icon;
          return (
            <div key={kpi.label} className="rounded-2xl border border-white/[.07] bg-[#091a21] p-5">
              <div className="flex items-center justify-between">
                <span className="text-xs text-slate-400">{kpi.label}</span>
                <IconComp className={`size-4 ${kpi.color}`} />
              </div>
              <b className="mt-3 block text-2xl font-extrabold text-white">{kpi.value}</b>
              <span className="mt-1 block text-[11px] text-slate-500">{kpi.sub}</span>
            </div>
          );
        })}
      </div>

      {/* Tabs */}
      <div className="mb-6 flex gap-2 overflow-x-auto border-b border-white/[.08] pb-3">
        {[
          { id: "USERS" as const, label: `Người dùng (${users.length})` },
          { id: "TOURNAMENTS" as const, label: `Giải đấu (${tournaments.length})` },
          { id: "AI" as const, label: `Giám sát AI (${aiLogs.length})` },
          { id: "AUDIT" as const, label: `Nhật ký hệ thống (${auditLogs.length})` },
        ].map((item) => (
          <button
            key={item.id}
            onClick={() => setTab(item.id)}
            className={`shrink-0 rounded-xl px-4 py-2 text-xs font-bold transition ${
              tab === item.id
                ? "bg-cyan-600 text-white"
                : "border border-white/10 bg-white/[.03] text-slate-400 hover:text-white"
            }`}
          >
            {item.label}
          </button>
        ))}
      </div>

      {loading ? (
        <div className="flex min-h-48 items-center justify-center gap-2 text-sm text-slate-400">
          <Loader2 className="size-5 animate-spin text-cyan-400" /> Đang tải dữ liệu quản trị...
        </div>
      ) : (
        <>
          {/* Tab 1: Users */}
          {tab === "USERS" && (
            <section className="space-y-4">
              <div className="relative max-w-md">
                <Search className="absolute left-3.5 top-3 size-4 text-slate-500" />
                <input
                  value={userQuery}
                  onChange={(e) => setUserQuery(e.target.value)}
                  placeholder="Tìm theo tên hoặc email..."
                  className="h-10 w-full rounded-xl border border-white/10 bg-[#081820] pl-10 pr-4 text-xs text-white outline-none focus:border-cyan-500/60"
                />
              </div>

              <div className="overflow-x-auto rounded-2xl border border-white/[.08] bg-[#091a21]">
                <table className="w-full min-w-[700px] text-left text-xs">
                  <thead className="border-b border-white/[.06] text-[10px] uppercase text-slate-500">
                    <tr>
                      <th className="px-4 py-3.5">Người dùng</th>
                      <th className="px-4 py-3.5">Vai trò hệ thống</th>
                      <th className="px-4 py-3.5">Xác thực Email</th>
                      <th className="px-4 py-3.5">Trạng thái</th>
                      <th className="px-4 py-3.5 text-right">Thao tác</th>
                    </tr>
                  </thead>
                  <tbody className="divide-y divide-white/[.05]">
                    {filteredUsers.map((u) => (
                      <tr key={u.id} className="hover:bg-white/[.02]">
                        <td className="px-4 py-3.5">
                          <b className="block text-white">{u.fullName}</b>
                          <span className="text-[11px] text-slate-400">{u.email}</span>
                        </td>
                        <td className="px-4 py-3.5">
                          <span
                            className={`rounded-full px-2.5 py-0.5 text-[10px] font-bold ${
                              u.systemRole === "ADMIN"
                                ? "bg-amber-400/15 text-amber-300"
                                : "bg-white/5 text-slate-300"
                            }`}
                          >
                            {u.systemRole}
                          </span>
                        </td>
                        <td className="px-4 py-3.5">
                          {u.emailVerified ? (
                            <span className="inline-flex items-center gap-1 text-emerald-400">
                              <CheckCircle2 className="size-3.5" /> Đã xác thực
                            </span>
                          ) : (
                            <span className="text-slate-500">Chưa xác thực</span>
                          )}
                        </td>
                        <td className="px-4 py-3.5">
                          <span
                            className={`rounded-full px-2.5 py-0.5 text-[10px] font-bold ${
                              u.active
                                ? "bg-emerald-400/15 text-emerald-300"
                                : "bg-rose-500/15 text-rose-300"
                            }`}
                          >
                            {u.active ? "Hoạt động" : "Đã khóa"}
                          </span>
                        </td>
                        <td className="px-4 py-3.5 text-right">
                          {u.email !== user.email && (
                            <button
                              onClick={() => void toggleUserActive(u)}
                              className={`inline-flex items-center gap-1.5 rounded-lg border px-3 py-1.5 text-[11px] font-bold transition ${
                                u.active
                                  ? "border-rose-400/25 bg-rose-500/10 text-rose-300 hover:bg-rose-500/20"
                                  : "border-emerald-400/25 bg-emerald-500/10 text-emerald-300 hover:bg-emerald-500/20"
                              }`}
                            >
                              {u.active ? (
                                <>
                                  <Lock className="size-3" /> Khóa
                                </>
                              ) : (
                                <>
                                  <Unlock className="size-3" /> Mở khóa
                                </>
                              )}
                            </button>
                          )}
                        </td>
                      </tr>
                    ))}
                  </tbody>
                </table>
              </div>
            </section>
          )}

          {/* Tab 2: Tournaments */}
          {tab === "TOURNAMENTS" && (
            <section className="overflow-x-auto rounded-2xl border border-white/[.08] bg-[#091a21]">
              {tournaments.length === 0 ? (
                <div className="p-10 text-center text-xs text-slate-500">
                  Chưa có giải đấu nào được tạo trên hệ thống.
                </div>
              ) : (
                <table className="w-full min-w-[700px] text-left text-xs">
                  <thead className="border-b border-white/[.06] text-[10px] uppercase text-slate-500">
                    <tr>
                      <th className="px-4 py-3.5">Giải đấu</th>
                      <th className="px-4 py-3.5">Môn</th>
                      <th className="px-4 py-3.5">Hiển thị</th>
                      <th className="px-4 py-3.5">Trạng thái</th>
                      <th className="px-4 py-3.5 text-right">Kiểm duyệt</th>
                    </tr>
                  </thead>
                  <tbody className="divide-y divide-white/[.05]">
                    {tournaments.map((t) => (
                      <tr key={t.id} className="hover:bg-white/[.02]">
                        <td className="px-4 py-3.5">
                          <Link
                            to={`/t/${t.code}`}
                            className="font-bold text-white hover:text-cyan-400"
                          >
                            {t.title}
                          </Link>
                          <span className="block font-mono text-[10px] text-slate-500">
                            /t/{t.code} · Mã mời: {t.inviteCode}
                          </span>
                        </td>
                        <td className="px-4 py-3.5 text-slate-300">{t.sport}</td>
                        <td className="px-4 py-3.5">
                          {t.visibility === "PUBLIC" ? (
                            <span className="inline-flex items-center gap-1 rounded-full bg-emerald-400/15 px-2.5 py-0.5 text-[10px] font-bold text-emerald-300">
                              <Eye className="size-3" /> Công khai
                            </span>
                          ) : (
                            <span className="inline-flex items-center gap-1 rounded-full bg-amber-400/15 px-2.5 py-0.5 text-[10px] font-bold text-amber-300">
                              <EyeOff className="size-3" /> Nội bộ
                            </span>
                          )}
                        </td>
                        <td className="px-4 py-3.5 text-slate-300">{t.status}</td>
                        <td className="px-4 py-3.5 text-right">
                          <button
                            onClick={() => void toggleVisibility(t)}
                            className="rounded-lg border border-white/10 bg-white/[.04] px-3 py-1.5 text-[11px] font-bold text-slate-200 hover:border-cyan-400/40"
                          >
                            {t.visibility === "PUBLIC" ? "Ẩn về Nội bộ" : "Hiện Công khai"}
                          </button>
                        </td>
                      </tr>
                    ))}
                  </tbody>
                </table>
              )}
            </section>
          )}

          {/* Tab 3: AI Usage */}
          {tab === "AI" && (
            <section className="rounded-2xl border border-white/[.08] bg-[#091a21] p-6">
              {aiLogs.length === 0 ? (
                <p className="text-center text-xs text-slate-500">
                  Chưa phát sinh lượt gọi AI nào trong bảng <code>ai_usage</code>.
                </p>
              ) : (
                <div className="space-y-2.5">
                  {aiLogs.map((a) => (
                    <div
                      key={a.id}
                      className="flex flex-wrap items-center justify-between gap-2 rounded-xl border border-white/[.05] bg-black/20 px-4 py-3 text-xs"
                    >
                      <div>
                        <b className="text-white">{a.featureType}</b>
                        <span className="ml-2 text-slate-500">
                          User #{a.userId ?? "Guest"} · Giải #{a.tournamentId ?? "—"}
                        </span>
                      </div>
                      <div className="flex items-center gap-3">
                        <span className="text-cyan-300">
                          {a.promptTokens + a.completionTokens} tokens
                        </span>
                        <span className="rounded bg-white/5 px-2 py-0.5 text-[10px] font-bold text-slate-300">
                          {a.status}
                        </span>
                      </div>
                    </div>
                  ))}
                </div>
              )}
            </section>
          )}

          {/* Tab 4: Audit Logs */}
          {tab === "AUDIT" && (
            <section className="rounded-2xl border border-white/[.08] bg-[#091a21] p-6">
              {auditLogs.length === 0 ? (
                <p className="text-center text-xs text-slate-500">Chưa có nhật ký hệ thống.</p>
              ) : (
                <div className="space-y-2.5">
                  {auditLogs.map((log) => (
                    <div
                      key={log.id}
                      className="flex flex-col justify-between gap-2 rounded-xl border border-white/[.05] bg-black/20 p-3.5 text-xs sm:flex-row sm:items-center"
                    >
                      <div>
                        <b className="text-white">{log.action}</b>
                        <span className="ml-2 text-slate-400">
                          ({log.targetType}: {log.targetId})
                        </span>
                        <p className="mt-1 text-[11px] text-slate-500">
                          Thực hiện bởi {log.actorName}
                        </p>
                      </div>
                      <span
                        className={`w-fit rounded px-2 py-0.5 text-[10px] font-bold ${
                          log.severity === "CRITICAL"
                            ? "bg-rose-500/15 text-rose-300"
                            : log.severity === "WARNING"
                              ? "bg-amber-400/15 text-amber-300"
                              : "bg-cyan-400/15 text-cyan-300"
                        }`}
                      >
                        {log.severity}
                      </span>
                    </div>
                  ))}
                </div>
              )}
            </section>
          )}
        </>
      )}
    </main>
  );
}
