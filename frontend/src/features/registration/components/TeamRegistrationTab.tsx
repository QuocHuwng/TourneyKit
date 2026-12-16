import axios from "axios";
import { useEffect, useState } from "react";
import {
  AlertCircle,
  Check,
  Copy,
  Filter,
  Link as LinkIcon,
  Loader2,
  RotateCcw,
  ShieldCheck,
  Users,
  X,
} from "lucide-react";
import { Link } from "react-router-dom";
import {
  approveTeamApi,
  type BackendTeam,
  getOrganizerTeamsApi,
  rejectTeamApi,
} from "@/features/registration/registrationApi";
import {
  type DynamicRegistrationEntry,
  getTournamentRegistrationConfigApi,
  listOrganizerRegistrationEntriesApi,
  type RegistrationEntryStatus,
  reviewRegistrationEntryApi,
  type TournamentEventConfig,
} from "@/features/registration/registrationConfigApi";
import { PARTICIPATION_TYPE_LABELS } from "@/features/sport/sportApi";
import type { Tournament } from "@/types/common";

interface TeamRegistrationTabProps {
  tournament: Tournament;
}

const ENTRY_STATUS_STYLES: Record<RegistrationEntryStatus, { label: string; cls: string }> = {
  PENDING: { label: "Chờ duyệt", cls: "bg-amber-400/15 text-amber-300 border-amber-400/25" },
  APPROVED: { label: "Đã duyệt", cls: "bg-emerald-500/15 text-emerald-300 border-emerald-500/25" },
  REJECTED: { label: "Từ chối", cls: "bg-rose-500/15 text-rose-300 border-rose-500/25" },
  WITHDRAWN: { label: "Đã rút", cls: "bg-slate-600/25 text-slate-300 border-slate-500/25" },
};

export function TeamRegistrationTab({ tournament }: TeamRegistrationTabProps) {
  const [teams, setTeams] = useState<BackendTeam[]>([]);
  const [entries, setEntries] = useState<DynamicRegistrationEntry[]>([]);
  const [events, setEvents] = useState<TournamentEventConfig[]>([]);
  const [eventFilter, setEventFilter] = useState<string>("");
  const [statusFilter, setStatusFilter] = useState<string>("");
  const [loading, setLoading] = useState(true);
  const [reviewingId, setReviewingId] = useState<number | null>(null);
  const [reviewError, setReviewError] = useState<string | null>(null);
  const [copied, setCopied] = useState(false);

  const loadAll = async (nextEventId = eventFilter, nextStatus = statusFilter) => {
    setLoading(true);
    setReviewError(null);
    try {
      const [teamList, entryList, cfg] = await Promise.all([
        getOrganizerTeamsApi(tournament.id),
        listOrganizerRegistrationEntriesApi(tournament.id, {
          eventId: nextEventId ? Number(nextEventId) : undefined,
          status: nextStatus ? (nextStatus as RegistrationEntryStatus) : undefined,
        }),
        getTournamentRegistrationConfigApi(tournament.id),
      ]);
      setTeams(teamList);
      setEntries(entryList);
      setEvents(cfg.events);
    } catch {
      setTeams([]);
      setEntries([]);
    } finally {
      setLoading(false);
    }
  };

  useEffect(() => {
    void loadAll();
  }, [tournament.id]);

  const handleFilterChange = (nextEvent: string, nextStatus: string) => {
    setEventFilter(nextEvent);
    setStatusFilter(nextStatus);
    void loadAll(nextEvent, nextStatus);
  };

  const handleReviewEntry = async (
    entryId: number,
    targetStatus: RegistrationEntryStatus,
    askNote = false
  ) => {
    let reviewNote: string | undefined;
    if (askNote) {
      const input = window.prompt("Nhập lý do từ chối (tùy chọn):");
      if (input === null) return;
      reviewNote = input.trim() || undefined;
    }
    setReviewingId(entryId);
    setReviewError(null);
    try {
      await reviewRegistrationEntryApi(tournament.id, entryId, { targetStatus, reviewNote });
      await loadAll();
    } catch (err) {
      setReviewError(
        axios.isAxiosError(err)
          ? (err.response?.data as { message?: string } | undefined)?.message ||
              "Không thể cập nhật trạng thái xét duyệt."
          : "Không thể cập nhật trạng thái xét duyệt."
      );
    } finally {
      setReviewingId(null);
    }
  };

  const handleApproveLegacy = async (teamId: number) => {
    const updated = await approveTeamApi(tournament.id, teamId);
    setTeams((prev) => prev.map((t) => (t.id === teamId ? updated : t)));
  };

  const handleRejectLegacy = async (teamId: number) => {
    const updated = await rejectTeamApi(tournament.id, teamId);
    setTeams((prev) => prev.map((t) => (t.id === teamId ? updated : t)));
  };

  const pendingTeams = teams.filter((t) => t.registrationStatus === "PENDING");
  const approvedTeams = teams.filter((t) => t.registrationStatus === "APPROVED");

  const copyInvite = () => {
    navigator.clipboard?.writeText(`${window.location.origin}/join/${tournament.inviteCode}`);
    setCopied(true);
    setTimeout(() => setCopied(false), 1800);
  };

  return (
    <div className="space-y-6">
      <div className="flex flex-col justify-between gap-4 rounded-2xl border border-white/[.08] bg-[#091a21] p-5 lg:flex-row lg:items-center">
        <div>
          <p className="text-[10px] font-bold uppercase tracking-[.14em] text-cyan-400">
            Cổng đăng ký bằng mã mời
          </p>
          <div className="mt-2 flex flex-wrap items-center gap-3">
            <span className="rounded-lg border border-cyan-500/30 bg-cyan-500/10 px-3 py-1.5 font-mono text-sm font-extrabold tracking-wider text-cyan-300">
              {tournament.inviteCode}
            </span>
            <button
              onClick={copyInvite}
              className="inline-flex items-center gap-1.5 rounded-lg border border-white/10 bg-white/[.04] px-3 py-1.5 text-xs font-semibold text-slate-200 hover:border-cyan-400/40"
            >
              {copied ? <Check className="size-3.5 text-emerald-400" /> : <Copy className="size-3.5" />}
              {copied ? "Đã copy link mời" : "Copy link mời"}
            </button>
            <Link
              to={`/join/${tournament.inviteCode}`}
              className="inline-flex items-center gap-1.5 text-xs font-semibold text-cyan-400 hover:underline"
            >
              <LinkIcon className="size-3.5" /> Mở form đăng ký
            </Link>
          </div>
        </div>
      </div>

      {/* Dynamic Registration Entries Review Section (Stage 4 Review API) */}
      <section className="rounded-2xl border border-white/[.08] bg-[#091a21] p-5">
        <div className="mb-4 flex flex-wrap items-center justify-between gap-3">
          <div>
            <h3 className="text-sm font-bold text-white">
              Hồ sơ đăng ký theo nội dung ({entries.length})
            </h3>
            <p className="mt-0.5 text-xs text-slate-400">
              Xét duyệt từng nội dung (Cá nhân / Đôi / Đội / Đa nội dung) và tự động đồng bộ danh sách thi đấu.
            </p>
          </div>
          <div className="flex flex-wrap items-center gap-2">
            <Filter className="size-3.5 text-slate-500" />
            <select
              value={eventFilter}
              onChange={(e) => handleFilterChange(e.target.value, statusFilter)}
              className="h-9 rounded-lg border border-white/10 bg-[#041015] px-2.5 text-xs text-white outline-none"
            >
              <option value="">Tất cả nội dung</option>
              {events.map((ev) => (
                <option key={ev.id} value={ev.id}>
                  {ev.name} ({ev.eventCode})
                </option>
              ))}
            </select>
            <select
              value={statusFilter}
              onChange={(e) => handleFilterChange(eventFilter, e.target.value)}
              className="h-9 rounded-lg border border-white/10 bg-[#041015] px-2.5 text-xs text-white outline-none"
            >
              <option value="">Tất cả trạng thái</option>
              <option value="PENDING">Chờ duyệt</option>
              <option value="APPROVED">Đã duyệt</option>
              <option value="REJECTED">Từ chối</option>
              <option value="WITHDRAWN">Đã rút</option>
            </select>
          </div>
        </div>

        {reviewError && (
          <div className="mb-4 flex items-center gap-2 rounded-xl border border-rose-500/35 bg-rose-500/10 p-3 text-xs text-rose-200">
            <AlertCircle className="size-4 shrink-0 text-rose-400" />
            {reviewError}
          </div>
        )}

        {loading ? (
          <div className="flex min-h-24 items-center justify-center gap-2 text-xs text-slate-400">
            <Loader2 className="size-4 animate-spin text-cyan-400" /> Đang tải hồ sơ đăng ký...
          </div>
        ) : entries.length === 0 ? (
          <p className="rounded-xl border border-white/[.06] bg-[#041015] p-4 text-xs text-slate-500">
            Chưa có hồ sơ đăng ký động nào khớp bộ lọc hiện tại.
          </p>
        ) : (
          <div className="space-y-3">
            {entries.map((entry) => {
              const badge = ENTRY_STATUS_STYLES[entry.status];
              return (
                <div
                  key={entry.id}
                  className="flex flex-col justify-between gap-4 rounded-xl border border-white/[.07] bg-[#041015] p-4 lg:flex-row lg:items-center"
                >
                  <div className="space-y-1.5">
                    <div className="flex flex-wrap items-center gap-2">
                      <b className="text-sm text-white">{entry.entryName}</b>
                      <span className={`rounded-full border px-2 py-0.5 text-[10px] font-bold ${badge.cls}`}>
                        {badge.label}
                      </span>
                      {entry.eventName && (
                        <span className="rounded-md bg-cyan-500/10 px-2 py-0.5 text-[10px] font-semibold text-cyan-300">
                          {entry.eventName}
                        </span>
                      )}
                      {entry.participationType && (
                        <span className="rounded-md bg-white/[.05] px-2 py-0.5 text-[10px] text-slate-300">
                          {PARTICIPATION_TYPE_LABELS[entry.participationType]}
                        </span>
                      )}
                    </div>

                    <div className="flex flex-wrap gap-2 text-[11px] text-slate-400">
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
                            <span title="Đã khóa snapshot">
                              <ShieldCheck className="size-3 text-emerald-400" />
                            </span>
                          )}
                        </span>
                      ))}
                    </div>

                    {entry.reviewNote && (
                      <p className="text-[11px] text-slate-400">
                        Ghi chú BTC: <span className="text-slate-200">{entry.reviewNote}</span>
                      </p>
                    )}
                  </div>

                  <div className="flex shrink-0 flex-wrap items-center gap-2">
                    {entry.status === "PENDING" && (
                      <>
                        <button
                          type="button"
                          disabled={reviewingId === entry.id}
                          onClick={() => void handleReviewEntry(entry.id, "APPROVED")}
                          className="inline-flex items-center gap-1 rounded-lg bg-emerald-600 px-3 py-1.5 text-xs font-bold text-white hover:bg-emerald-500 disabled:opacity-50"
                        >
                          <Check className="size-3.5" /> Duyệt
                        </button>
                        <button
                          type="button"
                          disabled={reviewingId === entry.id}
                          onClick={() => void handleReviewEntry(entry.id, "REJECTED", true)}
                          className="inline-flex items-center gap-1 rounded-lg border border-rose-400/25 bg-rose-500/10 px-3 py-1.5 text-xs font-bold text-rose-300 hover:bg-rose-500/20 disabled:opacity-50"
                        >
                          <X className="size-3.5" /> Từ chối
                        </button>
                      </>
                    )}
                    {entry.status === "REJECTED" && (
                      <button
                        type="button"
                        disabled={reviewingId === entry.id}
                        onClick={() => void handleReviewEntry(entry.id, "APPROVED")}
                        className="inline-flex items-center gap-1 rounded-lg border border-cyan-500/35 bg-cyan-500/10 px-3 py-1.5 text-xs font-bold text-cyan-200 hover:bg-cyan-500/20 disabled:opacity-50"
                      >
                        <RotateCcw className="size-3.5" /> Duyệt lại
                      </button>
                    )}
                  </div>
                </div>
              );
            })}
          </div>
        )}
      </section>

      {/* Legacy Teams Section (preserved 100% for backward compatibility) */}
      {!loading && (
        <>
          {pendingTeams.length > 0 && (
            <section>
              <h3 className="mb-3 text-sm font-bold text-white">
                Đội chờ duyệt (Luồng đội truyền thống · {pendingTeams.length})
              </h3>
              <div className="grid gap-3 md:grid-cols-2">
                {pendingTeams.map((team) => (
                  <div
                    key={team.id}
                    className="flex items-center justify-between gap-4 rounded-2xl border border-amber-400/20 bg-amber-400/[.04] p-4"
                  >
                    <div>
                      <div className="flex items-center gap-2">
                        <b className="text-sm text-white">{team.name}</b>
                        <span className="rounded-full bg-amber-400/15 px-2 py-0.5 text-[9px] font-bold uppercase text-amber-300">
                          Chờ duyệt
                        </span>
                      </div>
                      <p className="mt-1 text-xs text-slate-400">
                        Đội trưởng: {team.captainName} · {team.players.length} thành viên
                      </p>
                    </div>
                    <div className="flex items-center gap-2">
                      <button
                        onClick={() => void handleApproveLegacy(team.id)}
                        className="inline-flex items-center gap-1 rounded-lg bg-emerald-600 px-3 py-1.5 text-xs font-bold text-white hover:bg-emerald-500"
                      >
                        <Check className="size-3.5" /> Duyệt
                      </button>
                      <button
                        onClick={() => void handleRejectLegacy(team.id)}
                        className="inline-flex items-center gap-1 rounded-lg border border-rose-400/25 bg-rose-500/10 px-3 py-1.5 text-xs font-bold text-rose-300 hover:bg-rose-500/20"
                      >
                        <X className="size-3.5" /> Từ chối
                      </button>
                    </div>
                  </div>
                ))}
              </div>
            </section>
          )}

          <section>
            <h3 className="mb-3 text-sm font-bold text-white">
              Danh sách đơn vị thi đấu đã duyệt ({approvedTeams.length})
            </h3>
            {approvedTeams.length ? (
              <div className="grid gap-4 md:grid-cols-2 xl:grid-cols-4">
                {approvedTeams.map((team) => (
                  <div
                    key={team.id}
                    className="rounded-2xl border border-white/[.07] bg-[#091a21] p-4"
                  >
                    <div className="flex items-start justify-between gap-2">
                      <div className="flex items-center gap-3">
                        <span className="flex size-9 items-center justify-center rounded-xl bg-cyan-500/10 text-cyan-400">
                          <Users className="size-4" />
                        </span>
                        <div>
                          <b className="block text-sm text-white">{team.name}</b>
                          <span className="text-[10px] text-slate-500">
                            {team.players.length} thành viên
                          </span>
                        </div>
                      </div>
                      {team.seedNumber && (
                        <span className="rounded-md border border-amber-400/25 bg-amber-400/10 px-2 py-0.5 text-[10px] font-bold text-amber-300">
                          Hạt giống #{team.seedNumber}
                        </span>
                      )}
                    </div>
                    {team.players.length > 0 && (
                      <div className="mt-3 space-y-1 border-t border-white/[.05] pt-3">
                        {team.players.map((p) => (
                          <div key={p.id} className="flex justify-between text-[11px] text-slate-400">
                            <span>{p.fullName}</span>
                            <span className="text-slate-600">
                              {p.jerseyNumber ? `#${p.jerseyNumber}` : ""} {p.position || ""}
                            </span>
                          </div>
                        ))}
                      </div>
                    )}
                  </div>
                ))}
              </div>
            ) : (
              <p className="rounded-xl border border-white/[.06] bg-[#091a21] p-4 text-xs text-slate-500">
                Chưa có đội/VĐV nào được duyệt trong giải này.
              </p>
            )}
          </section>
        </>
      )}
    </div>
  );
}
