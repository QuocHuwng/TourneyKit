import axios from "axios";
import { useEffect, useState } from "react";
import {
  AlertCircle,
  CheckCircle2,
  Loader2,
  Lock,
  RefreshCw,
  Save,
  Sparkles,
} from "lucide-react";
import { EventConfigSection } from "@/features/registration/components/EventConfigSection";
import { FieldConfigSection } from "@/features/registration/components/FieldConfigSection";
import {
  getTournamentRegistrationConfigApi,
  type TournamentRegistrationConfig,
  triggerAutoCloneApi,
  updateTournamentSportConfigApi,
} from "@/features/registration/registrationConfigApi";
import {
  getPublicSportsApi,
  PARTICIPATION_TYPE_LABELS,
  type SportSummary,
} from "@/features/sport/sportApi";
import type { Tournament } from "@/types/common";

interface RegistrationConfigTabProps {
  tournament: Tournament;
}

export function RegistrationConfigTab({ tournament }: RegistrationConfigTabProps) {
  const [config, setConfig] = useState<TournamentRegistrationConfig | null>(null);
  const [sports, setSports] = useState<SportSummary[]>([]);
  const [loading, setLoading] = useState(true);
  const [loadError, setLoadError] = useState<string | null>(null);

  const [selectedSportId, setSelectedSportId] = useState<number | "">("");
  const [allowMultiEvent, setAllowMultiEvent] = useState(false);
  const [maxEventsPerAthlete, setMaxEventsPerAthlete] = useState(3);
  const [savingSport, setSavingSport] = useState(false);
  const [cloning, setCloning] = useState(false);
  const [feedback, setFeedback] = useState<{ type: "ok" | "err"; text: string } | null>(null);

  const loadData = async () => {
    setLoading(true);
    setLoadError(null);
    try {
      const [cfg, sportList] = await Promise.all([
        getTournamentRegistrationConfigApi(tournament.id),
        getPublicSportsApi(),
      ]);
      setConfig(cfg);
      setSports(sportList);
      setSelectedSportId(cfg.sportId ?? "");
      setAllowMultiEvent(cfg.allowMultiEventRegistration);
      setMaxEventsPerAthlete(cfg.maxEventsPerAthlete);
    } catch (err) {
      setLoadError(
        axios.isAxiosError(err)
          ? (err.response?.data as { message?: string } | undefined)?.message ||
              "Không thể tải cấu hình đăng ký của giải đấu."
          : "Không thể tải cấu hình đăng ký của giải đấu."
      );
    } finally {
      setLoading(false);
    }
  };

  useEffect(() => {
    void loadData();
  }, [tournament.id]);

  const handleSaveSportConfig = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!selectedSportId) {
      setFeedback({ type: "err", text: "Vui lòng chọn môn thể thao hợp lệ." });
      return;
    }
    setSavingSport(true);
    setFeedback(null);
    try {
      const updated = await updateTournamentSportConfigApi(tournament.id, {
        sportId: Number(selectedSportId),
        allowMultiEventRegistration: allowMultiEvent,
        maxEventsPerAthlete,
        autoCloneDefaults: true,
      });
      setConfig(updated);
      setFeedback({
        type: "ok",
        text: `Đã lưu cấu hình môn ${updated.sportName} và đồng bộ các trường mẫu còn thiếu.`,
      });
    } catch (err) {
      setFeedback({
        type: "err",
        text: axios.isAxiosError(err)
          ? (err.response?.data as { message?: string } | undefined)?.message ||
              "Không thể cập nhật cấu hình môn thể thao."
          : "Không thể cập nhật cấu hình môn thể thao.",
      });
    } finally {
      setSavingSport(false);
    }
  };

  const handleAutoClone = async () => {
    setCloning(true);
    setFeedback(null);
    try {
      const summary = await triggerAutoCloneApi(tournament.id);
      await loadData();
      setFeedback({
        type: "ok",
        text: `Đồng bộ hoàn tất: +${summary.clonedEvents} nội dung mới (bỏ qua ${summary.skippedEvents}), +${summary.clonedFields} trường mới (bỏ qua ${summary.skippedFields} trường đã có/đã chỉnh sửa).`,
      });
    } catch (err) {
      setFeedback({
        type: "err",
        text: axios.isAxiosError(err)
          ? (err.response?.data as { message?: string } | undefined)?.message ||
              "Không thể đồng bộ cấu hình mẫu."
          : "Không thể đồng bộ cấu hình mẫu.",
      });
    } finally {
      setCloning(false);
    }
  };

  if (loading) {
    return (
      <div className="flex min-h-40 items-center justify-center gap-2 text-xs text-slate-400">
        <Loader2 className="size-4 animate-spin text-cyan-400" /> Đang tải cấu hình đăng ký theo môn...
      </div>
    );
  }

  if (loadError || !config) {
    return (
      <div className="flex flex-wrap items-center justify-between gap-3 rounded-2xl border border-rose-500/35 bg-rose-500/10 p-5 text-xs text-rose-200">
        <div className="flex items-center gap-2">
          <AlertCircle className="size-4 shrink-0 text-rose-400" />
          <span>{loadError || "Không tìm thấy cấu hình đăng ký."}</span>
        </div>
        <button
          type="button"
          onClick={() => void loadData()}
          className="inline-flex items-center gap-1.5 rounded-lg border border-rose-400/30 bg-rose-500/15 px-3 py-1.5 font-bold text-rose-100"
        >
          <RefreshCw className="size-3.5" /> Thử lại
        </button>
      </div>
    );
  }

  return (
    <div className="space-y-6">
      {config.hasExistingRegistrations && (
        <div className="flex items-start gap-3 rounded-2xl border border-amber-400/30 bg-amber-400/[.07] p-4 text-xs text-amber-200">
          <Lock className="mt-0.5 size-4 shrink-0 text-amber-300" />
          <div>
            <b className="block text-amber-100">Chế độ bảo vệ toàn vẹn dữ liệu đăng ký đang bật</b>
            <span>
              Giải đấu đã có hồ sơ đăng ký. Hệ thống khóa đổi môn thể thao và khóa đổi kiểu dữ liệu/phạm vi trường; thao tác xóa trường sẽ tự chuyển sang lưu trữ (Archive) để không làm mất dữ liệu lịch sử.
            </span>
          </div>
        </div>
      )}

      {feedback && (
        <div
          className={`flex items-center gap-2 rounded-xl border p-3.5 text-xs ${
            feedback.type === "ok"
              ? "border-emerald-500/35 bg-emerald-500/10 text-emerald-200"
              : "border-rose-500/35 bg-rose-500/10 text-rose-200"
          }`}
        >
          {feedback.type === "ok" ? (
            <CheckCircle2 className="size-4 shrink-0 text-emerald-400" />
          ) : (
            <AlertCircle className="size-4 shrink-0 text-rose-400" />
          )}
          {feedback.text}
        </div>
      )}

      {/* Block 1: Sport & Multi-Event Config */}
      <section className="rounded-2xl border border-white/[.08] bg-[#091a21] p-6">
        <div className="mb-4 flex flex-wrap items-center justify-between gap-3">
          <div>
            <h3 className="text-base font-bold text-white">Cấu hình Môn thể thao & Đa nội dung</h3>
            <p className="mt-0.5 text-xs text-slate-400">
              Hình thức hỗ trợ:{" "}
              <b className="text-slate-200">
                {config.supportedParticipationTypes.length
                  ? config.supportedParticipationTypes
                      .map((t) => PARTICIPATION_TYPE_LABELS[t])
                      .join(", ")
                  : "Chưa gắn môn chuẩn"}
              </b>{" "}
              · Quy tắc số áo:{" "}
              <b className="text-slate-200">
                {config.usesJerseyNumber
                  ? `${config.jerseyMin}–${config.jerseyMax}`
                  : "Không sử dụng số áo"}
              </b>
            </p>
          </div>
          {config.sportId && (
            <button
              type="button"
              disabled={cloning}
              onClick={() => void handleAutoClone()}
              className="inline-flex items-center gap-1.5 rounded-xl border border-cyan-500/35 bg-cyan-500/10 px-4 py-2 text-xs font-bold text-cyan-200 hover:bg-cyan-500/20 disabled:opacity-50"
            >
              {cloning ? (
                <Loader2 className="size-3.5 animate-spin" />
              ) : (
                <Sparkles className="size-3.5" />
              )}
              Đồng bộ từ mẫu môn
            </button>
          )}
        </div>

        <form onSubmit={handleSaveSportConfig} className="grid gap-4 md:grid-cols-3">
          <label className="block text-xs font-semibold text-slate-300">
            Môn thể thao chuẩn
            <select
              disabled={config.hasExistingRegistrations && config.sportId !== null}
              value={selectedSportId}
              onChange={(e) => setSelectedSportId(e.target.value ? Number(e.target.value) : "")}
              className="mt-1.5 h-10 w-full rounded-xl border border-white/10 bg-[#041015] px-3 text-xs text-white outline-none disabled:opacity-50"
            >
              <option value="">-- Chọn môn thể thao --</option>
              {sports.map((s) => (
                <option key={s.id} value={s.id}>
                  {s.name} ({s.code})
                </option>
              ))}
            </select>
          </label>

          <label className="block text-xs font-semibold text-slate-300">
            Số nội dung tối đa / VĐV
            <input
              type="number"
              min={1}
              max={20}
              value={maxEventsPerAthlete}
              onChange={(e) => setMaxEventsPerAthlete(Number(e.target.value))}
              className="mt-1.5 h-10 w-full rounded-xl border border-white/10 bg-[#041015] px-3 text-xs text-white"
            />
          </label>

          <div className="flex flex-col justify-between gap-2">
            <label className="flex cursor-pointer items-center gap-2 pt-5 text-xs text-slate-200">
              <input
                type="checkbox"
                checked={allowMultiEvent}
                onChange={(e) => setAllowMultiEvent(e.target.checked)}
                className="size-4 accent-cyan-500"
              />
              Cho phép đăng ký nhiều nội dung
            </label>
            <button
              type="submit"
              disabled={savingSport || !selectedSportId}
              className="inline-flex items-center justify-center gap-1.5 rounded-xl bg-cyan-600 px-4 py-2 text-xs font-bold text-white hover:bg-cyan-500 disabled:opacity-50"
            >
              {savingSport ? <Loader2 className="size-3.5 animate-spin" /> : <Save className="size-3.5" />}
              Lưu cấu hình môn
            </button>
          </div>
        </form>
      </section>

      {/* Block 2: Tournament Events */}
      <EventConfigSection
        tournamentId={tournament.id}
        events={config.events}
        supportedParticipationTypes={config.supportedParticipationTypes}
        onChanged={loadData}
      />

      {/* Block 3: Dynamic Registration Fields */}
      <FieldConfigSection
        tournamentId={tournament.id}
        fields={config.fields}
        hasExistingRegistrations={config.hasExistingRegistrations}
        onChanged={loadData}
      />
    </div>
  );
}
