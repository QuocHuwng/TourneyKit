import { useEffect, useState } from "react";
import {
  CheckCircle2,
  Eye,
  EyeOff,
  FileClock,
  Lock,
  ShieldAlert,
  Unlock,
} from "lucide-react";
import {
  type BackendAuditLog,
  type BackendTournament,
  getTournamentAuditLogsApi,
  updateTournamentSettingsApi,
} from "@/features/tournament/tournamentApi";
import type { Tournament, VisibilityMode } from "@/types/common";

interface SettingsAuditTabProps {
  tournament: Tournament;
  onUpdated?: (updated: BackendTournament) => void;
}

const STATUS_OPTIONS: { value: BackendTournament["status"]; label: string }[] = [
  { value: "DRAFT", label: "Nháp" },
  { value: "REGISTRATION", label: "Đăng ký" },
  { value: "DRAWN", label: "Đã bốc thăm" },
  { value: "IN_PROGRESS", label: "Đang diễn ra" },
  { value: "COMPLETED", label: "Kết thúc" },
];

function labelToBackendStatus(label: string): BackendTournament["status"] {
  return STATUS_OPTIONS.find((o) => o.label === label)?.value || "REGISTRATION";
}

export function SettingsAuditTab({ tournament, onUpdated }: SettingsAuditTabProps) {
  const [venue, setVenue] = useState(tournament.venue);
  const [visibility, setVisibility] = useState<VisibilityMode>(tournament.visibility);
  const [status, setStatus] = useState<BackendTournament["status"]>(
    labelToBackendStatus(tournament.status)
  );
  const [auditLogs, setAuditLogs] = useState<BackendAuditLog[]>([]);
  const [savedNotice, setSavedNotice] = useState(false);

  const loadLogs = async () => {
    try {
      const logs = await getTournamentAuditLogsApi(tournament.id);
      setAuditLogs(logs);
    } catch {
      setAuditLogs([]);
    }
  };

  useEffect(() => {
    setVenue(tournament.venue);
    setVisibility(tournament.visibility);
    setStatus(labelToBackendStatus(tournament.status));
    void loadLogs();
  }, [tournament.id]);

  const handleSave = async (e: React.FormEvent) => {
    e.preventDefault();
    const updated = await updateTournamentSettingsApi(tournament.id, {
      venueAddress: venue,
      visibility,
      status,
    });
    onUpdated?.(updated);
    setSavedNotice(true);
    void loadLogs();
    setTimeout(() => setSavedNotice(false), 2500);
  };

  const toggleLock = async () => {
    const updated = await updateTournamentSettingsApi(tournament.id, {
      locked: !tournament.isLocked,
    });
    onUpdated?.(updated);
    void loadLogs();
  };

  return (
    <div className="grid gap-6 xl:grid-cols-[1fr_440px]">
      <form
        onSubmit={(e) => void handleSave(e)}
        className="space-y-5 rounded-2xl border border-white/[.08] bg-[#091a21] p-6"
      >
        <div className="flex flex-wrap items-center justify-between gap-3 border-b border-white/[.06] pb-4">
          <div>
            <h3 className="text-base font-extrabold text-white">Cài đặt giải đấu & Khóa dữ liệu (F09)</h3>
            <p className="mt-1 text-xs text-slate-400">
              Khi đã có kết quả trận đấu, hệ thống khóa thay đổi thể thức và bốc thăm lại để tránh sai lệch.
            </p>
          </div>
          <button
            type="button"
            onClick={() => void toggleLock()}
            className={`inline-flex items-center gap-1.5 rounded-xl border px-3.5 py-2 text-xs font-bold transition ${
              tournament.isLocked
                ? "border-amber-400/30 bg-amber-400/10 text-amber-300 hover:bg-amber-400/20"
                : "border-emerald-400/30 bg-emerald-500/10 text-emerald-300 hover:bg-emerald-500/20"
            }`}
          >
            {tournament.isLocked ? (
              <>
                <Unlock className="size-3.5" /> Mở khóa cấu hình
              </>
            ) : (
              <>
                <Lock className="size-3.5" /> Khóa dữ liệu giải
              </>
            )}
          </button>
        </div>

        <label className="block text-xs font-semibold text-slate-300">
          Địa điểm thi đấu
          <input
            value={venue}
            onChange={(e) => setVenue(e.target.value)}
            className="mt-1.5 h-11 w-full rounded-xl border border-white/10 bg-[#041015] px-4 text-sm text-white outline-none focus:border-cyan-500/60"
          />
        </label>

        <div className="grid gap-4 sm:grid-cols-2">
          <label className="block text-xs font-semibold text-slate-300">
            Trạng thái giải
            <select
              value={status}
              onChange={(e) => setStatus(e.target.value as BackendTournament["status"])}
              className="mt-1.5 h-11 w-full rounded-xl border border-white/10 bg-[#041015] px-3 text-sm text-white outline-none"
            >
              {STATUS_OPTIONS.map((st) => (
                <option key={st.value} value={st.value}>
                  {st.label}
                </option>
              ))}
            </select>
          </label>

          <div>
            <span className="block text-xs font-semibold text-slate-300">Chế độ hiển thị</span>
            <div className="mt-1.5 grid grid-cols-2 gap-2">
              <button
                type="button"
                onClick={() => setVisibility("PUBLIC")}
                className={`flex h-11 items-center justify-center gap-1.5 rounded-xl border text-xs font-bold ${
                  visibility === "PUBLIC"
                    ? "border-cyan-500/50 bg-cyan-500/15 text-cyan-200"
                    : "border-white/10 bg-[#041015] text-slate-400"
                }`}
              >
                <Eye className="size-3.5" /> Công khai
              </button>
              <button
                type="button"
                onClick={() => setVisibility("INTERNAL")}
                className={`flex h-11 items-center justify-center gap-1.5 rounded-xl border text-xs font-bold ${
                  visibility === "INTERNAL"
                    ? "border-amber-400/50 bg-amber-400/15 text-amber-200"
                    : "border-white/10 bg-[#041015] text-slate-400"
                }`}
              >
                <EyeOff className="size-3.5" /> Nội bộ
              </button>
            </div>
          </div>
        </div>

        {tournament.isLocked && (
          <div className="flex items-start gap-2.5 rounded-xl border border-amber-400/20 bg-amber-400/[.06] p-3.5 text-xs text-amber-200">
            <ShieldAlert className="mt-0.5 size-4 shrink-0 text-amber-400" />
            <span>
              Thể thức thi đấu, danh sách hạt giống và cấu hình điểm đang bị khóa. Mọi thao tác mở khóa đều được ghi vào nhật ký kiểm toán.
            </span>
          </div>
        )}

        <div className="flex items-center justify-between pt-2">
          {savedNotice ? (
            <span className="inline-flex items-center gap-1.5 text-xs text-emerald-300">
              <CheckCircle2 className="size-4" /> Đã lưu cấu hình và ghi nhận audit_logs.
            </span>
          ) : (
            <span />
          )}
          <button
            type="submit"
            className="rounded-xl bg-cyan-600 px-5 py-2.5 text-xs font-bold text-white hover:bg-cyan-500"
          >
            Lưu thay đổi
          </button>
        </div>
      </form>

      <div className="rounded-2xl border border-white/[.08] bg-[#091a21] p-6">
        <div className="mb-4 flex items-center justify-between">
          <h3 className="flex items-center gap-2 text-sm font-extrabold text-white">
            <FileClock className="size-4 text-cyan-400" /> Nhật ký hoạt động (audit_logs)
          </h3>
          <span className="text-[11px] text-slate-500">{auditLogs.length} bản ghi</span>
        </div>

        <div className="space-y-3">
          {auditLogs.map((log) => (
            <div
              key={log.id}
              className="rounded-xl border border-white/[.06] bg-black/20 p-3.5 text-xs"
            >
              <div className="flex items-center justify-between gap-2">
                <b className="text-white">{log.action}</b>
                <span
                  className={`rounded px-1.5 py-0.5 text-[9px] font-bold ${
                    log.severity === "CRITICAL"
                      ? "bg-rose-400/15 text-rose-300"
                      : log.severity === "WARNING"
                        ? "bg-amber-400/15 text-amber-300"
                        : "bg-cyan-400/15 text-cyan-300"
                  }`}
                >
                  {log.severity}
                </span>
              </div>
              <p className="mt-1 text-slate-400">
                Đối tượng: {log.targetType} #{log.targetId}
              </p>
              <p className="mt-1 text-[10px] text-slate-500">
                {log.actorName} · {new Date(log.createdAt).toLocaleString("vi-VN")}
              </p>
            </div>
          ))}
        </div>
      </div>
    </div>
  );
}
