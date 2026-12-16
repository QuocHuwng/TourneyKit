import axios from "axios";
import { useEffect, useState } from "react";
import { Link } from "react-router-dom";
import {
  AlertCircle,
  ClipboardList,
  Loader2,
  LogIn,
  ShieldCheck,
  Undo2,
  UserPlus,
} from "lucide-react";
import {
  getMyRegistrationsApi,
  type RegistrationDetail,
  type RegistrationStatus,
  withdrawMyEntryApi,
} from "@/features/registration/dynamicRegistrationApi";
import type { RegistrationEntryStatus } from "@/features/registration/registrationConfigApi";
import { PARTICIPATION_TYPE_LABELS } from "@/features/sport/sportApi";
import { useAuthStore } from "@/stores/authStore";

const REG_STATUS_MAP: Record<RegistrationStatus, { label: string; cls: string }> = {
  PENDING: { label: "Chờ duyệt", cls: "bg-amber-400/15 text-amber-300 border-amber-400/25" },
  PARTIAL_REVIEWED: {
    label: "Đang xét duyệt",
    cls: "bg-sky-400/15 text-sky-300 border-sky-400/25",
  },
  PARTIAL_APPROVED: {
    label: "Duyệt một phần",
    cls: "bg-cyan-400/15 text-cyan-300 border-cyan-400/25",
  },
  APPROVED: { label: "Đã duyệt toàn bộ", cls: "bg-emerald-500/15 text-emerald-300 border-emerald-500/25" },
  REJECTED: { label: "Bị từ chối", cls: "bg-rose-500/15 text-rose-300 border-rose-500/25" },
  WITHDRAWN: { label: "Đã rút toàn bộ", cls: "bg-slate-600/25 text-slate-300 border-slate-500/25" },
};

const ENTRY_STATUS_MAP: Record<RegistrationEntryStatus, { label: string; cls: string }> = {
  PENDING: { label: "Chờ BTC duyệt", cls: "bg-amber-400/15 text-amber-300" },
  APPROVED: { label: "Đã duyệt", cls: "bg-emerald-500/15 text-emerald-300" },
  REJECTED: { label: "Bị từ chối", cls: "bg-rose-500/15 text-rose-300" },
  WITHDRAWN: { label: "Đã rút", cls: "bg-slate-600/30 text-slate-300" },
};

export function MyRegistrationsPage() {
  const { user, isAuthenticated } = useAuthStore();
  const [registrations, setRegistrations] = useState<RegistrationDetail[]>([]);
  const [loading, setLoading] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [withdrawingKey, setWithdrawingKey] = useState<string | null>(null);

  const loadMine = async () => {
    setLoading(true);
    setError(null);
    try {
      const list = await getMyRegistrationsApi();
      setRegistrations(list);
    } catch (err) {
      setError(
        axios.isAxiosError(err)
          ? (err.response?.data as { message?: string } | undefined)?.message ||
              "Không thể tải danh sách hồ sơ đăng ký của bạn."
          : "Không thể tải danh sách hồ sơ đăng ký của bạn."
      );
    } finally {
      setLoading(false);
    }
  };

  useEffect(() => {
    if (!isAuthenticated) {
      setRegistrations([]);
      return;
    }
    void loadMine();
  }, [isAuthenticated]);

  const handleWithdraw = async (registrationId: number, entryId: number, entryName: string) => {
    if (!window.confirm(`Bạn chắc chắn muốn rút nội dung "${entryName}"?`)) return;
    const key = `${registrationId}-${entryId}`;
    setWithdrawingKey(key);
    setError(null);
    try {
      await withdrawMyEntryApi(registrationId, entryId);
      await loadMine();
    } catch (err) {
      setError(
        axios.isAxiosError(err)
          ? (err.response?.data as { message?: string } | undefined)?.message ||
              "Không thể rút nội dung đăng ký."
          : "Không thể rút nội dung đăng ký."
      );
    } finally {
      setWithdrawingKey(null);
    }
  };

  if (!isAuthenticated) {
    return (
      <main className="mx-auto max-w-2xl px-5 py-16 text-center">
        <div className="rounded-2xl border border-white/[.08] bg-[#091a21] p-10">
          <ClipboardList className="mx-auto size-10 text-cyan-400" />
          <h1 className="mt-4 text-2xl font-extrabold text-white">
            Đăng nhập để xem hồ sơ đăng ký của bạn
          </h1>
          <p className="mt-2 text-xs text-slate-400">
            Theo dõi trạng thái xét duyệt từng nội dung thi đấu và rút đăng ký khi cần.
          </p>
          <div className="mt-6 flex justify-center">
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
      <section className="mb-8 flex flex-col justify-between gap-4 rounded-2xl border border-white/[.08] bg-[#091a21] p-6 md:flex-row md:items-center">
        <div>
          <p className="text-[10px] font-extrabold uppercase tracking-[.16em] text-cyan-400">
            Hồ sơ vận động viên & Đăng ký đa nội dung
          </p>
          <h1 className="mt-1 text-2xl font-extrabold text-white">
            Hồ sơ đăng ký của tôi ({registrations.length})
          </h1>
          <p className="mt-1 text-xs text-slate-400">
            Tài khoản: {user?.fullName} ({user?.email})
          </p>
        </div>

        <div className="flex flex-wrap gap-2.5">
          <Link
            to="/my-teams"
            className="rounded-xl border border-white/10 bg-white/[.03] px-4 py-2.5 text-xs font-semibold text-slate-200 hover:border-cyan-500/40"
          >
            Đội của tôi (Legacy)
          </Link>
          <Link
            to="/join/NEW"
            className="inline-flex items-center gap-1.5 rounded-xl bg-cyan-600 px-5 py-2.5 text-xs font-bold text-white hover:bg-cyan-500"
          >
            <UserPlus className="size-4" /> Đăng ký giải bằng mã mời
          </Link>
        </div>
      </section>

      {error && (
        <div className="mb-5 flex items-center gap-2 rounded-xl border border-rose-500/35 bg-rose-500/10 p-4 text-xs text-rose-200">
          <AlertCircle className="size-4 shrink-0 text-rose-400" />
          {error}
        </div>
      )}

      {loading ? (
        <div className="flex min-h-48 items-center justify-center gap-2 text-sm text-slate-400">
          <Loader2 className="size-5 animate-spin text-cyan-400" /> Đang tải hồ sơ đăng ký...
        </div>
      ) : registrations.length === 0 ? (
        <div className="flex min-h-60 flex-col items-center justify-center rounded-2xl border border-dashed border-white/10 bg-[#091a21]/60 p-10 text-center">
          <ClipboardList className="size-10 text-cyan-400" />
          <h2 className="mt-4 text-lg font-extrabold text-white">Bạn chưa có hồ sơ đăng ký nào</h2>
          <p className="mt-1.5 max-w-md text-xs text-slate-400">
            Nhập mã mời do Ban tổ chức gửi để đăng ký cá nhân, đôi, đội hoặc nhiều nội dung cùng lúc.
          </p>
          <Link
            to="/join/NEW"
            className="mt-5 inline-flex items-center gap-2 rounded-xl bg-cyan-600 px-5 py-2.5 text-xs font-bold text-white hover:bg-cyan-500"
          >
            <UserPlus className="size-4" /> Nhập mã mời đăng ký
          </Link>
        </div>
      ) : (
        <div className="space-y-5">
          {registrations.map((reg) => {
            const parentBadge = REG_STATUS_MAP[reg.status];
            return (
              <div
                key={reg.id}
                className="rounded-2xl border border-white/[.08] bg-[#091a21] p-6"
              >
                <div className="mb-4 flex flex-wrap items-center justify-between gap-3 border-b border-white/[.06] pb-4">
                  <div>
                    <div className="flex flex-wrap items-center gap-2">
                      <span className="font-mono text-xs font-bold text-cyan-300">
                        Hồ sơ #{reg.id}
                      </span>
                      <span
                        className={`rounded-full border px-2.5 py-0.5 text-[10px] font-bold ${parentBadge.cls}`}
                      >
                        {parentBadge.label}
                      </span>
                    </div>
                    <p className="mt-1 text-xs text-slate-400">
                      Liên hệ: {reg.contactName} · {reg.contactEmail}
                      {reg.contactPhone ? ` · ${reg.contactPhone}` : ""} · Gửi lúc{" "}
                      {new Date(reg.createdAt).toLocaleString("vi-VN")}
                    </p>
                  </div>
                </div>

                <div className="space-y-3">
                  {reg.entries.map((entry) => {
                    const entryBadge = ENTRY_STATUS_MAP[entry.status];
                    const canWithdraw = entry.status === "PENDING" || entry.status === "REJECTED";
                    const wKey = `${reg.id}-${entry.id}`;
                    return (
                      <div
                        key={entry.id}
                        className="flex flex-col justify-between gap-3 rounded-xl border border-white/[.07] bg-[#041015] p-4 sm:flex-row sm:items-center"
                      >
                        <div className="space-y-1.5">
                          <div className="flex flex-wrap items-center gap-2">
                            <b className="text-sm text-white">{entry.entryName}</b>
                            <span className={`rounded-full px-2 py-0.5 text-[10px] font-bold ${entryBadge.cls}`}>
                              {entryBadge.label}
                            </span>
                            {entry.eventName && (
                              <span className="rounded bg-cyan-500/10 px-2 py-0.5 text-[10px] font-semibold text-cyan-300">
                                {entry.eventName}
                              </span>
                            )}
                            {entry.participationType && (
                              <span className="rounded bg-white/[.05] px-2 py-0.5 text-[10px] text-slate-300">
                                {PARTICIPATION_TYPE_LABELS[entry.participationType]}
                              </span>
                            )}
                          </div>

                          <div className="flex flex-wrap gap-1.5 text-[11px] text-slate-400">
                            {entry.participants.map((p) => (
                              <span
                                key={p.id}
                                className="inline-flex items-center gap-1 rounded-md border border-white/[.06] bg-white/[.02] px-2 py-0.5 text-slate-300"
                              >
                                {p.fullName || `VĐV #${p.athleteId}`}
                                {p.jerseyNumber !== null && (
                                  <span className="font-mono text-cyan-300">#{p.jerseyNumber}</span>
                                )}
                                {p.snapshotLockedAt && (
                                  <span title="Đã khóa hồ sơ lịch sử">
                                    <ShieldCheck className="size-3 text-emerald-400" />
                                  </span>
                                )}
                              </span>
                            ))}
                          </div>

                          {entry.reviewNote && (
                            <p className="text-[11px] text-slate-400">
                              Phản hồi BTC: <span className="text-slate-200">{entry.reviewNote}</span>
                            </p>
                          )}
                        </div>

                        {canWithdraw && (
                          <button
                            type="button"
                            disabled={withdrawingKey === wKey}
                            onClick={() => void handleWithdraw(reg.id, entry.id, entry.entryName)}
                            className="inline-flex shrink-0 items-center gap-1.5 rounded-lg border border-rose-400/25 bg-rose-500/10 px-3 py-1.5 text-xs font-bold text-rose-300 hover:bg-rose-500/20 disabled:opacity-50"
                          >
                            {withdrawingKey === wKey ? (
                              <Loader2 className="size-3.5 animate-spin" />
                            ) : (
                              <Undo2 className="size-3.5" />
                            )}
                            Rút đăng ký
                          </button>
                        )}
                      </div>
                    );
                  })}
                </div>
              </div>
            );
          })}
        </div>
      )}
    </main>
  );
}
