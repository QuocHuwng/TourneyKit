import axios from "axios";
import { useEffect, useState } from "react";
import { useNavigate } from "react-router-dom";
import {
  AlertCircle,
  CheckCircle2,
  Eye,
  EyeOff,
  Loader2,
  RefreshCw,
  Sparkles,
} from "lucide-react";
import { SportVisual } from "@/components/ui/SportVisual";
import { FORMAT_LABELS, SPORT_VISUAL_MAP } from "@/constants/sports";
import {
  FIELD_SCOPE_LABELS,
  getPublicSportDetailApi,
  getPublicSportsApi,
  PARTICIPATION_TYPE_LABELS,
  type SportDetail,
  type SportSummary,
} from "@/features/sport/sportApi";
import { createTournamentApi } from "@/features/tournament/tournamentApi";
import type { SportType, TournamentFormat, VisibilityMode } from "@/types/common";

export function CreateTournamentPage() {
  const navigate = useNavigate();
  const [submitting, setSubmitting] = useState(false);
  const [submitError, setSubmitError] = useState<string | null>(null);

  const [sports, setSports] = useState<SportSummary[]>([]);
  const [sportsLoading, setSportsLoading] = useState(true);
  const [sportsError, setSportsError] = useState<string | null>(null);
  const [selectedSportId, setSelectedSportId] = useState<number | null>(null);
  const [sportDetail, setSportDetail] = useState<SportDetail | null>(null);
  const [detailLoading, setDetailLoading] = useState(false);

  const [allowMultiEvent, setAllowMultiEvent] = useState(false);
  const [maxEventsPerAthlete, setMaxEventsPerAthlete] = useState(3);

  const [aiPrompt, setAiPrompt] = useState(
    "Giải Pickleball Nội bộ Công ty, 8 đội chia bảng + knock-out, 2 sân tại The Global City, đánh 08:00 - 17:00, mỗi trận 30 phút, nghỉ tối thiểu 25 phút"
  );
  const [aiApplied, setAiApplied] = useState(false);

  const [title, setTitle] = useState("");
  const [venue, setVenue] = useState("Sân vận động Hoa Lư, TP.HCM");
  const [dateRange, setDateRange] = useState("22 — 24 Thg 8, 2026");
  const [visibility, setVisibility] = useState<VisibilityMode>("PUBLIC");
  const [format, setFormat] = useState<TournamentFormat>("GROUP_KNOCKOUT");
  const [courtCount, setCourtCount] = useState(3);
  const [timeWindow, setTimeWindow] = useState("08:00 – 18:00");
  const [matchDuration, setMatchDuration] = useState(45);
  const [minRest, setMinRest] = useState(30);
  const [maxMatchesPerDay, setMaxMatchesPerDay] = useState(3);
  const [pointsWin, setPointsWin] = useState(3);
  const [pointsDraw, setPointsDraw] = useState(1);
  const [pointsLoss, setPointsLoss] = useState(0);

  const loadSports = async () => {
    setSportsLoading(true);
    setSportsError(null);
    try {
      const list = await getPublicSportsApi();
      setSports(list);
      if (list.length > 0 && selectedSportId === null) {
        setSelectedSportId(list[0].id);
        setAllowMultiEvent(list[0].allowMultiEventDefault);
      }
    } catch {
      setSports([]);
      setSelectedSportId(null);
      setSportDetail(null);
      setSportsError(
        "Không thể tải danh mục môn thể thao từ máy chủ (/api/public/sports). Vui lòng kiểm tra Backend và thử lại."
      );
    } finally {
      setSportsLoading(false);
    }
  };

  useEffect(() => {
    void loadSports();
  }, []);

  useEffect(() => {
    if (selectedSportId === null) {
      setSportDetail(null);
      return;
    }
    let active = true;
    setDetailLoading(true);
    getPublicSportDetailApi(selectedSportId)
      .then((detail) => {
        if (!active) return;
        setSportDetail(detail);
        setAllowMultiEvent(detail.allowMultiEventDefault);
      })
      .catch(() => {
        if (active) setSportDetail(null);
      })
      .finally(() => {
        if (active) setDetailLoading(false);
      });
    return () => {
      active = false;
    };
  }, [selectedSportId]);

  const selectedSport = sports.find((s) => s.id === selectedSportId) || null;
  const visualKey: SportType =
    selectedSport && (selectedSport.name as SportType) in SPORT_VISUAL_MAP
      ? (selectedSport.name as SportType)
      : "Khác";

  const handleAiFill = () => {
    const p = aiPrompt.toLowerCase();
    setTitle(
      p.includes("pickleball")
        ? "Giải Pickleball Nội bộ Công ty 2026"
        : p.includes("cầu lông")
          ? "Giải Cầu lông Nội bộ Mùa Thu 2026"
          : "Giải Thể thao Nội bộ TourneyKit 2026"
    );
    const matched = sports.find(
      (s) =>
        (p.includes("pickleball") && s.code === "PICKLEBALL") ||
        (p.includes("cầu lông") && s.code === "BADMINTON") ||
        (p.includes("esports") && s.code === "ESPORTS") ||
        (p.includes("bóng đá") && s.code === "FOOTBALL")
    );
    if (matched) {
      setSelectedSportId(matched.id);
    }
    if (p.includes("nội bộ")) setVisibility("INTERNAL");
    if (p.includes("vòng tròn")) setFormat("ROUND_ROBIN");
    else if (p.includes("loại trực tiếp")) setFormat("KNOCKOUT");
    else setFormat("GROUP_KNOCKOUT");
    setCourtCount(2);
    setMatchDuration(30);
    setMinRest(25);
    setVenue("The Global City, TP.HCM");
    setAiApplied(true);
  };

  const handleSubmit = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!selectedSport) {
      setSubmitError("Vui lòng chọn môn thể thao hợp lệ từ danh mục hệ thống.");
      return;
    }
    setSubmitting(true);
    setSubmitError(null);
    try {
      const [startRaw, endRaw] = timeWindow.split(/[–-]/).map((s) => s.trim());
      // Backend POST /api/tournaments automatically executes Auto-Clone inside the same transaction
      await createTournamentApi({
        title: title.trim() || "Giải đấu TourneyKit mới",
        sport: selectedSport.name,
        sportId: selectedSport.id,
        allowMultiEventRegistration: allowMultiEvent,
        maxEventsPerAthlete,
        venueAddress: venue,
        visibility,
        format,
        venueNames: Array.from({ length: courtCount }, (_, i) => `Sân ${i + 1}`),
        timeWindowStart:
          startRaw && /^\d{2}:\d{2}/.test(startRaw) ? `${startRaw}:00`.slice(0, 8) : "08:00:00",
        timeWindowEnd:
          endRaw && /^\d{2}:\d{2}/.test(endRaw) ? `${endRaw}:00`.slice(0, 8) : "18:00:00",
        matchDurationMinutes: matchDuration,
        minRestMinutes: minRest,
        maxMatchesPerDay,
        pointsWin,
        pointsDraw,
        pointsLoss,
      });
      navigate("/my-tournaments");
    } catch (err) {
      if (axios.isAxiosError(err)) {
        const msg = (err.response?.data as { message?: string } | undefined)?.message;
        setSubmitError(
          msg || "Không thể tạo giải. Vui lòng đăng nhập và kiểm tra Backend (:8080)."
        );
      } else {
        setSubmitError("Có lỗi xảy ra khi tạo giải đấu.");
      }
    } finally {
      setSubmitting(false);
    }
  };

  return (
    <main className="mx-auto max-w-5xl px-5 py-10 lg:px-8">
      <div className="mb-8">
        <p className="mb-1.5 text-[11px] font-extrabold uppercase tracking-[.16em] text-cyan-400">
          Cấu hình giải đấu (F02 & F13)
        </p>
        <h1 className="text-3xl font-extrabold text-white">Tạo giải đấu mới</h1>
      </div>

      {/* AI Create from Natural Language */}
      <div className="mb-8 rounded-2xl border border-teal-400/25 bg-[linear-gradient(135deg,rgba(20,184,166,.12),rgba(9,26,33,.95)_60%)] p-5">
        <div className="mb-2 flex items-center gap-2 text-xs font-extrabold uppercase tracking-wider text-teal-300">
          <Sparkles className="size-4" /> Tạo giải nhanh bằng AI (điền sẵn form để bạn kiểm tra)
        </div>
        <div className="flex flex-col gap-3 sm:flex-row">
          <input
            value={aiPrompt}
            onChange={(e) => setAiPrompt(e.target.value)}
            className="h-11 flex-1 rounded-xl border border-white/10 bg-[#041015] px-4 text-xs text-white outline-none focus:border-teal-400/60"
          />
          <button
            type="button"
            onClick={handleAiFill}
            className="rounded-xl bg-teal-600 px-5 py-2.5 text-xs font-bold text-white hover:bg-teal-500"
          >
            AI điền sẵn cấu hình
          </button>
        </div>
        {aiApplied && (
          <p className="mt-2.5 flex items-center gap-1.5 text-xs text-emerald-300">
            <CheckCircle2 className="size-4" /> AI đã điền sẵn biểu mẫu bên dưới. Hãy rà soát lại và bấm "Tạo giải đấu" để xác nhận.
          </p>
        )}
      </div>

      <form onSubmit={handleSubmit} className="space-y-6">
        {submitError && (
          <div className="flex items-center gap-2 rounded-xl border border-rose-500/35 bg-rose-500/10 p-4 text-xs text-rose-200">
            <AlertCircle className="size-4 shrink-0 text-rose-400" />
            {submitError}
          </div>
        )}

        {/* Section 1: General + Sport Catalog + Auto-Clone Preview */}
        <section className="rounded-2xl border border-white/[.08] bg-[#091a21] p-6">
          <h2 className="mb-4 text-base font-bold text-white">
            1. Thông tin chung, Môn thể thao & Cấu hình đăng ký
          </h2>

          {sportsError && (
            <div className="mb-4 flex flex-wrap items-center justify-between gap-3 rounded-xl border border-rose-500/35 bg-rose-500/10 p-4 text-xs text-rose-200">
              <div className="flex items-center gap-2">
                <AlertCircle className="size-4 shrink-0 text-rose-400" />
                <span>{sportsError}</span>
              </div>
              <button
                type="button"
                onClick={() => void loadSports()}
                className="inline-flex items-center gap-1.5 rounded-lg border border-rose-400/30 bg-rose-500/15 px-3 py-1.5 text-xs font-bold text-rose-100 hover:bg-rose-500/25"
              >
                <RefreshCw className="size-3.5" /> Thử tải lại
              </button>
            </div>
          )}

          <div className="grid gap-5 lg:grid-cols-[1fr_290px]">
            <div className="space-y-4">
              <label className="block text-xs font-semibold text-slate-300">
                Tên giải đấu *
                <input
                  required
                  value={title}
                  onChange={(e) => setTitle(e.target.value)}
                  placeholder="VD: Giải Bóng đá Công ty Mùa Thu 2026"
                  className="mt-1.5 h-11 w-full rounded-xl border border-white/10 bg-[#041015] px-4 text-sm text-white outline-none focus:border-cyan-500/60"
                />
              </label>

              <div className="grid gap-4 sm:grid-cols-2">
                <label className="block text-xs font-semibold text-slate-300">
                  Môn thể thao (từ Sport Catalog) *
                  <select
                    required
                    disabled={sportsLoading || sports.length === 0}
                    value={selectedSportId ?? ""}
                    onChange={(e) => setSelectedSportId(Number(e.target.value))}
                    className="mt-1.5 h-11 w-full rounded-xl border border-white/10 bg-[#041015] px-3 text-sm text-white outline-none disabled:opacity-50"
                  >
                    {sportsLoading && <option value="">Đang tải danh mục môn...</option>}
                    {!sportsLoading && sports.length === 0 && (
                      <option value="">Không có dữ liệu môn thể thao</option>
                    )}
                    {sports.map((s) => (
                      <option key={s.id} value={s.id}>
                        {s.name} ({s.code})
                      </option>
                    ))}
                  </select>
                </label>
                <label className="block text-xs font-semibold text-slate-300">
                  Thời gian diễn ra
                  <input
                    value={dateRange}
                    onChange={(e) => setDateRange(e.target.value)}
                    className="mt-1.5 h-11 w-full rounded-xl border border-white/10 bg-[#041015] px-4 text-sm text-white outline-none"
                  />
                </label>
              </div>

              {/* Multi-event registration controls */}
              {selectedSport && (
                <div className="grid gap-4 rounded-xl border border-cyan-500/20 bg-cyan-500/[.05] p-4 sm:grid-cols-[1fr_180px]">
                  <label className="flex cursor-pointer items-start gap-3">
                    <input
                      type="checkbox"
                      checked={allowMultiEvent}
                      onChange={(e) => setAllowMultiEvent(e.target.checked)}
                      className="mt-1 size-4 accent-cyan-500"
                    />
                    <div>
                      <span className="block text-xs font-bold text-white">
                        Cho phép VĐV đăng ký nhiều nội dung trong 1 lần gửi
                      </span>
                      <span className="text-[11px] text-slate-400">
                        Phù hợp cho Cầu lông, Pickleball (vd: Đơn nam + Đôi nam). Hình thức hỗ trợ:{" "}
                        {selectedSport.supportedParticipationTypes
                          .map((t) => PARTICIPATION_TYPE_LABELS[t])
                          .join(", ")}
                        .
                      </span>
                    </div>
                  </label>
                  <label className="block text-xs font-semibold text-slate-300">
                    Tối đa nội dung / VĐV
                    <input
                      type="number"
                      min={1}
                      max={20}
                      value={maxEventsPerAthlete}
                      onChange={(e) => setMaxEventsPerAthlete(Number(e.target.value))}
                      className="mt-1.5 h-10 w-full rounded-xl border border-white/10 bg-[#041015] px-3 text-sm text-white"
                    />
                  </label>
                </div>
              )}

              <label className="block text-xs font-semibold text-slate-300">
                Địa điểm thi đấu
                <input
                  value={venue}
                  onChange={(e) => setVenue(e.target.value)}
                  className="mt-1.5 h-11 w-full rounded-xl border border-white/10 bg-[#041015] px-4 text-sm text-white outline-none"
                />
              </label>

              {/* Visibility */}
              <div>
                <span className="block text-xs font-semibold text-slate-300">Chế độ hiển thị</span>
                <div className="mt-2 grid gap-3 sm:grid-cols-2">
                  <button
                    type="button"
                    onClick={() => setVisibility("PUBLIC")}
                    className={`flex items-start gap-3 rounded-xl border p-3.5 text-left transition ${
                      visibility === "PUBLIC"
                        ? "border-cyan-500/50 bg-cyan-500/10"
                        : "border-white/10 bg-[#041015]"
                    }`}
                  >
                    <Eye className="mt-0.5 size-4 text-cyan-400" />
                    <div>
                      <b className="block text-xs text-white">Công khai trên trang chủ</b>
                      <span className="text-[11px] text-slate-400">
                        Hiển thị ở danh sách khám phá & lọc theo môn.
                      </span>
                    </div>
                  </button>
                  <button
                    type="button"
                    onClick={() => setVisibility("INTERNAL")}
                    className={`flex items-start gap-3 rounded-xl border p-3.5 text-left transition ${
                      visibility === "INTERNAL"
                        ? "border-amber-400/50 bg-amber-400/10"
                        : "border-white/10 bg-[#041015]"
                    }`}
                  >
                    <EyeOff className="mt-0.5 size-4 text-amber-400" />
                    <div>
                      <b className="block text-xs text-white">Nội bộ (chỉ xem qua link)</b>
                      <span className="text-[11px] text-slate-400">
                        Ẩn khỏi trang chủ, chỉ người có link /t/[mã] xem được.
                      </span>
                    </div>
                  </button>
                </div>
              </div>
            </div>

            {/* Right column: Sport Visual + Live Auto-Clone Preview */}
            <div className="overflow-hidden rounded-2xl border border-white/[.08] bg-[#041015]">
              <SportVisual type={SPORT_VISUAL_MAP[visualKey]} />
              <div className="space-y-3 p-4">
                <p className="text-[10px] font-bold uppercase tracking-wider text-cyan-400">
                  Cấu hình tự động sao chép (Auto-Clone)
                </p>
                {detailLoading ? (
                  <div className="flex items-center gap-2 text-xs text-slate-400">
                    <Loader2 className="size-3.5 animate-spin text-cyan-400" /> Đang tải cấu hình mẫu...
                  </div>
                ) : sportDetail ? (
                  <>
                    <div className="text-xs text-slate-300">
                      Số áo:{" "}
                      <b className="text-white">
                        {sportDetail.usesJerseyNumber
                          ? `${sportDetail.jerseyMin} – ${sportDetail.jerseyMax}`
                          : "Không sử dụng số áo"}
                      </b>
                    </div>
                    <div>
                      <p className="mb-1 text-[11px] font-semibold text-slate-400">
                        Nội dung mẫu ({sportDetail.defaultEvents.length}):
                      </p>
                      <div className="flex flex-wrap gap-1.5">
                        {sportDetail.defaultEvents.map((ev) => (
                          <span
                            key={ev.eventCode}
                            className="rounded-md border border-white/10 bg-white/[.04] px-2 py-0.5 text-[10px] font-semibold text-slate-200"
                          >
                            {ev.name}
                          </span>
                        ))}
                      </div>
                    </div>
                    <div>
                      <p className="mb-1 text-[11px] font-semibold text-slate-400">
                        Trường đăng ký mẫu ({sportDetail.fieldTemplates.length}):
                      </p>
                      <div className="max-h-28 space-y-1 overflow-y-auto pr-1">
                        {sportDetail.fieldTemplates.map((f) => (
                          <div
                            key={f.id}
                            className="flex items-center justify-between text-[11px] text-slate-300"
                          >
                            <span className="truncate">
                              {f.label}
                              {f.required && <span className="text-rose-400"> *</span>}
                            </span>
                            <span className="shrink-0 text-[10px] text-slate-500">
                              {FIELD_SCOPE_LABELS[f.scope]}
                            </span>
                          </div>
                        ))}
                      </div>
                    </div>
                    <p className="text-[10px] text-slate-500">
                      Sau khi tạo giải, bạn có thể tùy chỉnh riêng trong Workspace BTC mà không ảnh hưởng giải khác.
                    </p>
                  </>
                ) : (
                  <p className="text-xs text-slate-500">
                    Chọn môn thể thao để xem trước các nội dung và trường đăng ký mặc định.
                  </p>
                )}
              </div>
            </div>
          </div>
        </section>

        {/* Section 2: Format & Ranking */}
        <section className="rounded-2xl border border-white/[.08] bg-[#091a21] p-6">
          <h2 className="mb-4 text-base font-bold text-white">2. Thể thức & Quy tắc xếp hạng</h2>
          <div className="grid gap-4 sm:grid-cols-3">
            {(["ROUND_ROBIN", "KNOCKOUT", "GROUP_KNOCKOUT"] as TournamentFormat[]).map((f) => (
              <button
                type="button"
                key={f}
                onClick={() => setFormat(f)}
                className={`rounded-xl border p-3.5 text-left text-xs font-bold transition ${
                  format === f
                    ? "border-cyan-500/50 bg-cyan-500/10 text-white"
                    : "border-white/10 bg-[#041015] text-slate-400"
                }`}
              >
                {FORMAT_LABELS[f]}
              </button>
            ))}
          </div>
          <div className="mt-4 grid gap-4 sm:grid-cols-3">
            <label className="text-xs text-slate-300">
              Điểm Thắng
              <input
                type="number"
                value={pointsWin}
                onChange={(e) => setPointsWin(Number(e.target.value))}
                className="mt-1.5 h-10 w-full rounded-xl border border-white/10 bg-[#041015] px-3 text-sm text-white"
              />
            </label>
            <label className="text-xs text-slate-300">
              Điểm Hòa
              <input
                type="number"
                value={pointsDraw}
                onChange={(e) => setPointsDraw(Number(e.target.value))}
                className="mt-1.5 h-10 w-full rounded-xl border border-white/10 bg-[#041015] px-3 text-sm text-white"
              />
            </label>
            <label className="text-xs text-slate-300">
              Điểm Thua
              <input
                type="number"
                value={pointsLoss}
                onChange={(e) => setPointsLoss(Number(e.target.value))}
                className="mt-1.5 h-10 w-full rounded-xl border border-white/10 bg-[#041015] px-3 text-sm text-white"
              />
            </label>
          </div>
        </section>

        {/* Section 3: Scheduling Constraints */}
        <section className="rounded-2xl border border-white/[.08] bg-[#091a21] p-6">
          <h2 className="mb-4 text-base font-bold text-white">3. Ràng buộc tự động xếp lịch (F06)</h2>
          <div className="grid gap-4 sm:grid-cols-2 lg:grid-cols-4">
            <label className="text-xs text-slate-300">
              Số sân thi đấu
              <input
                type="number"
                min={1}
                max={8}
                value={courtCount}
                onChange={(e) => setCourtCount(Number(e.target.value))}
                className="mt-1.5 h-10 w-full rounded-xl border border-white/10 bg-[#041015] px-3 text-sm text-white"
              />
            </label>
            <label className="text-xs text-slate-300">
              Khung giờ cho phép
              <input
                value={timeWindow}
                onChange={(e) => setTimeWindow(e.target.value)}
                className="mt-1.5 h-10 w-full rounded-xl border border-white/10 bg-[#041015] px-3 text-sm text-white"
              />
            </label>
            <label className="text-xs text-slate-300">
              Thời lượng mỗi trận (phút)
              <input
                type="number"
                value={matchDuration}
                onChange={(e) => setMatchDuration(Number(e.target.value))}
                className="mt-1.5 h-10 w-full rounded-xl border border-white/10 bg-[#041015] px-3 text-sm text-white"
              />
            </label>
            <label className="text-xs text-slate-300">
              Nghỉ tối thiểu giữa 2 trận (phút)
              <input
                type="number"
                value={minRest}
                onChange={(e) => setMinRest(Number(e.target.value))}
                className="mt-1.5 h-10 w-full rounded-xl border border-white/10 bg-[#041015] px-3 text-sm text-white"
              />
            </label>
          </div>
          <div className="mt-4 max-w-xs">
            <label className="text-xs text-slate-300">
              Số trận tối đa mỗi đội / ngày
              <input
                type="number"
                min={1}
                max={6}
                value={maxMatchesPerDay}
                onChange={(e) => setMaxMatchesPerDay(Number(e.target.value))}
                className="mt-1.5 h-10 w-full rounded-xl border border-white/10 bg-[#041015] px-3 text-sm text-white"
              />
            </label>
          </div>
        </section>

        <div className="flex justify-end gap-3">
          <button
            type="button"
            onClick={() => navigate("/my-tournaments")}
            className="rounded-xl border border-white/10 px-5 py-3 text-sm font-semibold text-slate-300 hover:text-white"
          >
            Hủy
          </button>
          <button
            type="submit"
            disabled={submitting || !selectedSport}
            className="inline-flex items-center gap-2 rounded-xl bg-cyan-600 px-7 py-3 text-sm font-bold text-white shadow-lg shadow-cyan-950 hover:bg-cyan-500 disabled:opacity-60"
          >
            {submitting && <Loader2 className="size-4 animate-spin" />}
            Tạo giải đấu
          </button>
        </div>
      </form>
    </main>
  );
}
