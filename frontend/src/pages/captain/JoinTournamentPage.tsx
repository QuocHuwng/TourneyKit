import axios from "axios";
import { useEffect, useMemo, useState } from "react";
import { Link, useNavigate, useParams } from "react-router-dom";
import {
  AlertCircle,
  CheckCircle2,
  ClipboardList,
  Loader2,
  Lock,
  Search,
  Trophy,
  X,
} from "lucide-react";
import {
  type AthleteFormState,
  AthleteProfileFields,
} from "@/features/registration/components/AthleteProfileFields";
import { DynamicFieldRenderer } from "@/features/registration/components/DynamicFieldRenderer";
import {
  createEmptyMember,
  type TeamEntryFormState,
  TeamRosterSection,
} from "@/features/registration/components/TeamRosterSection";
import {
  type EntrySubmissionPayload,
  getPublicRegistrationSchemaApi,
  type PublicEventOption,
  type PublicRegistrationSchema,
  type RegistrationDetail,
  submitDynamicRegistrationApi,
} from "@/features/registration/dynamicRegistrationApi";
import {
  GENDER_RULE_LABELS,
  PARTICIPATION_TYPE_LABELS,
} from "@/features/sport/sportApi";
import { useAuthStore } from "@/stores/authStore";

function createBlankAthlete(defaultName = "", defaultEmail = ""): AthleteFormState {
  return {
    fullName: defaultName,
    email: defaultEmail,
    phone: "",
    gender: "",
    dateOfBirth: "",
    profileAttributes: {},
  };
}

function generateIdempotencyKey(): string {
  if (typeof crypto !== "undefined" && typeof crypto.randomUUID === "function") {
    return `reg-${crypto.randomUUID()}`;
  }
  return `reg-${Date.now()}-${Math.random().toString(36).slice(2, 10)}`;
}

export function JoinTournamentPage() {
  const { inviteCode: paramCode } = useParams();
  const navigate = useNavigate();
  const { user, isAuthenticated } = useAuthStore();

  const initialCode =
    paramCode && paramCode !== "NEW" && paramCode !== "SCL-2026" ? paramCode : "";

  const [codeInput, setCodeInput] = useState(initialCode);
  const [schema, setSchema] = useState<PublicRegistrationSchema | null>(null);
  const [schemaLoading, setSchemaLoading] = useState(Boolean(initialCode));
  const [schemaError, setSchemaError] = useState<string | null>(null);

  const [selectedEventIds, setSelectedEventIds] = useState<number[]>([]);
  const [contactName, setContactName] = useState(user?.fullName || "");
  const [contactEmail, setContactEmail] = useState(user?.email || "");
  const [contactPhone, setContactPhone] = useState("");

  const [primaryAthlete, setPrimaryAthlete] = useState<AthleteFormState>(() =>
    createBlankAthlete(user?.fullName || "", user?.email || "")
  );
  const [partnersByEvent, setPartnersByEvent] = useState<Record<number, AthleteFormState>>({});
  const [teamsByEvent, setTeamsByEvent] = useState<Record<number, TeamEntryFormState>>({});
  const [partAttrsByEvent, setPartAttrsByEvent] = useState<
    Record<number, Record<string, unknown>>
  >({});
  const [partnerPartAttrsByEvent, setPartnerPartAttrsByEvent] = useState<
    Record<number, Record<string, unknown>>
  >({});
  const [entryAttrsByEvent, setEntryAttrsByEvent] = useState<
    Record<number, Record<string, unknown>>
  >({});

  const [idempotencyKey, setIdempotencyKey] = useState<string>(() => generateIdempotencyKey());
  const [submitting, setSubmitting] = useState(false);
  const [submitError, setSubmitError] = useState<string | null>(null);
  const [submittedResult, setSubmittedResult] = useState<RegistrationDetail | null>(null);

  const handleClose = () => {
    if (window.history.length > 1) {
      navigate(-1);
    } else {
      navigate("/");
    }
  };

  const loadSchema = async (codeToLoad: string) => {
    const cleaned = codeToLoad.trim();
    if (!cleaned) {
      setSchemaError("Vui lòng nhập mã mời giải đấu (VD: TK-XXXXXX).");
      return;
    }
    setSchemaLoading(true);
    setSchemaError(null);
    setSubmitError(null);
    setSubmittedResult(null);
    try {
      const data = await getPublicRegistrationSchemaApi(cleaned);
      setSchema(data);
      setIdempotencyKey(generateIdempotencyKey());
      // Auto-select the first available open event if there is only 1 event
      const openEvents = data.events.filter(
        (ev) => ev.remainingSlots === null || ev.remainingSlots > 0
      );
      if (openEvents.length === 1) {
        setSelectedEventIds([openEvents[0].id]);
        ensureEventStateInitialized(openEvents[0]);
      } else {
        setSelectedEventIds([]);
      }
    } catch (err) {
      setSchema(null);
      if (axios.isAxiosError(err)) {
        const status = err.response?.status;
        const msg = (err.response?.data as { message?: string } | undefined)?.message;
        if (status === 404) {
          setSchemaError(msg || "Không tìm thấy giải đấu với mã mời này (404).");
        } else {
          setSchemaError(msg || "Không thể tải thông tin cấu hình đăng ký của giải đấu.");
        }
      } else {
        setSchemaError("Có lỗi xảy ra khi tải cấu hình giải đấu.");
      }
    } finally {
      setSchemaLoading(false);
    }
  };

  useEffect(() => {
    if (initialCode) {
      void loadSchema(initialCode);
    }
  }, [initialCode]);

  const ensureEventStateInitialized = (ev: PublicEventOption) => {
    if (ev.participationType === "PAIR") {
      setPartnersByEvent((prev) => (prev[ev.id] ? prev : { ...prev, [ev.id]: createBlankAthlete() }));
    }
    if (ev.participationType === "TEAM") {
      setTeamsByEvent((prev) => {
        if (prev[ev.id]) return prev;
        const count = Math.max(1, ev.minParticipants);
        const members = Array.from({ length: count }, (_, idx) => {
          const m = createEmptyMember(idx);
          if (idx === 0 && user) {
            m.fullName = user.fullName;
            m.email = user.email;
          }
          return m;
        });
        return {
          ...prev,
          [ev.id]: { teamName: "", teamAttributes: {}, members },
        };
      });
    }
  };

  const toggleEvent = (ev: PublicEventOption) => {
    if (!schema) return;
    if (ev.remainingSlots !== null && ev.remainingSlots <= 0) return;

    const alreadySelected = selectedEventIds.includes(ev.id);
    if (alreadySelected) {
      setSelectedEventIds((prev) => prev.filter((id) => id !== ev.id));
      return;
    }

    ensureEventStateInitialized(ev);
    if (schema.allowMultiEventRegistration) {
      if (selectedEventIds.length >= schema.maxEventsPerAthlete) {
        setSubmitError(
          `Giải đấu cho phép chọn tối đa ${schema.maxEventsPerAthlete} nội dung trong một lần đăng ký.`
        );
        return;
      }
      setSubmitError(null);
      setSelectedEventIds((prev) => [...prev, ev.id]);
    } else {
      setSubmitError(null);
      setSelectedEventIds([ev.id]);
    }
  };

  const fieldsByScope = useMemo(() => {
    const fields = schema?.fields ?? [];
    return {
      ATHLETE_PROFILE: fields.filter((f) => f.scope === "ATHLETE_PROFILE"),
      PARTICIPANT: fields.filter((f) => f.scope === "PARTICIPANT"),
      TEAM: fields.filter((f) => f.scope === "TEAM"),
      ENTRY: fields.filter((f) => f.scope === "ENTRY"),
    };
  }, [schema]);

  const selectedEvents = useMemo(
    () => (schema?.events ?? []).filter((ev) => selectedEventIds.includes(ev.id)),
    [schema, selectedEventIds]
  );

  const needsPrimaryAthlete = selectedEvents.some(
    (ev) => ev.participationType === "INDIVIDUAL" || ev.participationType === "PAIR"
  );
  const primaryRequiresGender = selectedEvents.some(
    (ev) =>
      (ev.participationType === "INDIVIDUAL" || ev.participationType === "PAIR") &&
      ev.genderRule !== "ANY"
  );

  const cleanAttributes = (obj: Record<string, unknown> | undefined) => {
    if (!obj) return undefined;
    const cleaned: Record<string, unknown> = {};
    for (const [k, v] of Object.entries(obj)) {
      if (v !== "" && v !== undefined && v !== null) {
        cleaned[k] = v;
      }
    }
    return Object.keys(cleaned).length > 0 ? cleaned : undefined;
  };

  const handleSubmit = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!schema) return;
    if (selectedEvents.length === 0) {
      setSubmitError("Vui lòng chọn ít nhất một nội dung thi đấu.");
      return;
    }
    setSubmitting(true);
    setSubmitError(null);

    try {
      const entryPayloads: EntrySubmissionPayload[] = selectedEvents.map((ev) => {
        const entryAttributes = cleanAttributes(entryAttrsByEvent[ev.id]);
        if (ev.participationType === "TEAM") {
          const teamState = teamsByEvent[ev.id];
          return {
            eventId: ev.id,
            team: {
              name: teamState.teamName.trim(),
              attributes: cleanAttributes(teamState.teamAttributes),
            },
            members: teamState.members.map((m) => ({
              fullName: m.fullName.trim(),
              email: m.email.trim() || undefined,
              phone: m.phone.trim() || undefined,
              gender: m.gender || undefined,
              role: m.role,
              jerseyNumber:
                schema.usesJerseyNumber && m.jerseyNumber.trim() !== ""
                  ? Number(m.jerseyNumber)
                  : undefined,
              profileAttributes: cleanAttributes(m.profileAttributes),
              participantAttributes: cleanAttributes(m.participantAttributes),
            })),
            entryAttributes,
          };
        }

        if (ev.participationType === "PAIR") {
          const partnerState = partnersByEvent[ev.id] || createBlankAthlete();
          return {
            eventId: ev.id,
            partner: {
              fullName: partnerState.fullName.trim(),
              email: partnerState.email.trim() || undefined,
              phone: partnerState.phone.trim() || undefined,
              gender: partnerState.gender || undefined,
              dateOfBirth: partnerState.dateOfBirth || undefined,
              profileAttributes: cleanAttributes(partnerState.profileAttributes),
            },
            participantAttributes: cleanAttributes(partAttrsByEvent[ev.id]),
            partnerParticipantAttributes: cleanAttributes(partnerPartAttrsByEvent[ev.id]),
            entryAttributes,
          };
        }

        return {
          eventId: ev.id,
          participantAttributes: cleanAttributes(partAttrsByEvent[ev.id]),
          entryAttributes,
        };
      });

      const result = await submitDynamicRegistrationApi(schema.inviteCode, {
        idempotencyKey,
        contact: {
          name: contactName.trim(),
          email: contactEmail.trim(),
          phone: contactPhone.trim() || undefined,
        },
        primaryAthlete: needsPrimaryAthlete
          ? {
              fullName: primaryAthlete.fullName.trim(),
              email: primaryAthlete.email.trim() || undefined,
              phone: primaryAthlete.phone.trim() || undefined,
              gender: primaryAthlete.gender || undefined,
              dateOfBirth: primaryAthlete.dateOfBirth || undefined,
              profileAttributes: cleanAttributes(primaryAthlete.profileAttributes),
            }
          : undefined,
        entries: entryPayloads,
      });

      setSubmittedResult(result);
    } catch (err) {
      if (axios.isAxiosError(err)) {
        const status = err.response?.status;
        const msg = (err.response?.data as { message?: string } | undefined)?.message;
        if (status === 409) {
          setSubmitError(`Xung đột đăng ký (409): ${msg || "Vận động viên/suất đăng ký bị trùng hoặc đã hết chỗ."}`);
        } else if (status === 404) {
          setSubmitError(`Không tìm thấy (404): ${msg || "Giải đấu hoặc nội dung không tồn tại."}`);
        } else if (status === 400) {
          setSubmitError(`Dữ liệu không hợp lệ (400): ${msg || "Vui lòng kiểm tra lại các trường bắt buộc."}`);
        } else {
          setSubmitError(msg || "Không thể gửi hồ sơ đăng ký. Vui lòng thử lại.");
        }
      } else {
        setSubmitError("Có lỗi xảy ra khi gửi hồ sơ đăng ký.");
      }
    } finally {
      setSubmitting(false);
    }
  };

  return (
    <main className="mx-auto max-w-4xl px-5 py-10 lg:px-8">
      {/* Header */}
      <div className="relative mb-6 rounded-2xl border border-cyan-500/25 bg-[#091a21] p-6 pr-14">
        <button
          type="button"
          onClick={handleClose}
          title="Đóng cổng đăng ký"
          aria-label="Đóng cổng đăng ký"
          className="absolute right-4 top-4 flex size-9 items-center justify-center rounded-xl border border-white/10 bg-white/[.04] text-slate-400 transition hover:border-rose-400/40 hover:bg-rose-500/10 hover:text-white"
        >
          <X className="size-4" />
        </button>
        <p className="text-[10px] font-extrabold uppercase tracking-[.16em] text-cyan-400">
          Cổng đăng ký giải đấu động
        </p>
        <h1 className="mt-2 text-2xl font-extrabold text-white">
          {schema ? schema.title : "Đăng ký tham gia giải đấu bằng mã mời"}
        </h1>
        <p className="mt-1 text-xs text-slate-400">
          {schema
            ? `Môn ${schema.sportName} · Biểu mẫu được sinh tự động theo cấu hình của Ban tổ chức.`
            : "Nhập mã mời (VD: TK-XXXXXX) để tải nội dung thi đấu và biểu mẫu đăng ký của giải."}
        </p>
      </div>

      {/* Invite code lookup bar */}
      <form
        onSubmit={(e) => {
          e.preventDefault();
          void loadSchema(codeInput);
        }}
        className="mb-6 flex flex-col gap-3 rounded-2xl border border-white/[.08] bg-[#091a21] p-4 sm:flex-row"
      >
        <input
          value={codeInput}
          onChange={(e) => setCodeInput(e.target.value)}
          placeholder="Nhập mã mời giải đấu (VD: TK-A1B2C3)"
          className="h-11 flex-1 rounded-xl border border-cyan-500/30 bg-[#041015] px-4 font-mono text-sm text-cyan-300 outline-none focus:border-cyan-400"
        />
        <button
          type="submit"
          disabled={schemaLoading}
          className="inline-flex items-center justify-center gap-2 rounded-xl bg-cyan-600 px-5 py-2.5 text-xs font-bold text-white hover:bg-cyan-500 disabled:opacity-60"
        >
          {schemaLoading ? <Loader2 className="size-4 animate-spin" /> : <Search className="size-4" />}
          Tải biểu mẫu giải
        </button>
      </form>

      {schemaError && (
        <div className="mb-6 flex items-center gap-2 rounded-xl border border-rose-500/35 bg-rose-500/10 p-4 text-xs text-rose-200">
          <AlertCircle className="size-4 shrink-0 text-rose-400" />
          {schemaError}
        </div>
      )}

      {schemaLoading ? (
        <div className="flex min-h-40 items-center justify-center gap-2 rounded-2xl border border-white/[.08] bg-[#091a21] text-sm text-slate-400">
          <Loader2 className="size-5 animate-spin text-cyan-400" /> Đang tải cấu hình đăng ký từ máy chủ...
        </div>
      ) : !schema ? null : !schema.registrationOpen ? (
        <div className="rounded-2xl border border-amber-400/30 bg-amber-400/10 p-8 text-center">
          <Lock className="mx-auto size-9 text-amber-300" />
          <h2 className="mt-3 text-lg font-extrabold text-white">Giải đấu hiện không mở đăng ký</h2>
          <p className="mt-1 text-xs text-amber-200/80">
            Trạng thái hiện tại của giải: <b>{schema.status}</b>. Vui lòng liên hệ Ban tổ chức nếu cần hỗ trợ.
          </p>
        </div>
      ) : !isAuthenticated ? (
        <div className="rounded-2xl border border-white/[.08] bg-[#091a21] p-8 text-center">
          <p className="text-sm font-semibold text-white">
            Vui lòng đăng nhập tài khoản TourneyKit để gửi hồ sơ đăng ký cho giải "{schema.title}".
          </p>
          <Link
            to="/login"
            className="mt-4 inline-block rounded-xl bg-cyan-600 px-5 py-2.5 text-xs font-bold text-white hover:bg-cyan-500"
          >
            Đăng nhập ngay
          </Link>
        </div>
      ) : submittedResult ? (
        <div className="rounded-2xl border border-emerald-400/30 bg-emerald-500/10 p-8 text-center">
          <CheckCircle2 className="mx-auto size-11 text-emerald-400" />
          <h2 className="mt-3 text-xl font-extrabold text-white">
            Gửi hồ sơ đăng ký thành công!
          </h2>
          <p className="mt-1.5 text-xs text-slate-300">
            Mã hồ sơ: <b className="font-mono text-cyan-300">#{submittedResult.id}</b> · Đã đăng ký{" "}
            <b>{submittedResult.entries.length}</b> nội dung (Trạng thái:{" "}
            <b className="text-amber-300">{submittedResult.status}</b>).
          </p>
          <div className="mx-auto mt-4 max-w-md space-y-1.5 text-left">
            {submittedResult.entries.map((entry) => (
              <div
                key={entry.id}
                className="flex items-center justify-between rounded-xl border border-white/10 bg-[#041015]/80 px-3.5 py-2 text-xs"
              >
                <span className="font-semibold text-white">{entry.eventName || entry.entryName}</span>
                <span className="text-[11px] text-amber-300">{entry.status}</span>
              </div>
            ))}
          </div>
          <div className="mt-6 flex flex-wrap justify-center gap-3">
            <Link
              to="/my-registrations"
              className="inline-flex items-center gap-1.5 rounded-xl bg-cyan-600 px-5 py-2.5 text-xs font-bold text-white hover:bg-cyan-500"
            >
              <ClipboardList className="size-4" /> Xem Hồ sơ đăng ký của tôi
            </Link>
            <button
              type="button"
              onClick={() => {
                setSubmittedResult(null);
                setIdempotencyKey(generateIdempotencyKey());
              }}
              className="rounded-xl border border-white/15 px-5 py-2.5 text-xs font-semibold text-slate-200 hover:bg-white/5"
            >
              Đăng ký hồ sơ khác
            </button>
          </div>
        </div>
      ) : (
        <form onSubmit={handleSubmit} className="space-y-6">
          {submitError && (
            <div className="flex items-start gap-2 rounded-xl border border-rose-500/35 bg-rose-500/10 p-4 text-xs text-rose-200">
              <AlertCircle className="mt-0.5 size-4 shrink-0 text-rose-400" />
              <span>{submitError}</span>
            </div>
          )}

          {/* Step 1: Select Event(s) */}
          <section className="rounded-2xl border border-white/[.08] bg-[#091a21] p-5">
            <div className="mb-3 flex flex-wrap items-center justify-between gap-2">
              <div>
                <h2 className="flex items-center gap-2 text-sm font-bold text-white">
                  <Trophy className="size-4 text-cyan-400" />
                  1. Chọn nội dung thi đấu
                </h2>
                <p className="mt-0.5 text-xs text-slate-400">
                  {schema.allowMultiEventRegistration
                    ? `Cho phép chọn nhiều nội dung trong 1 lần gửi (đã chọn ${selectedEventIds.length}/${schema.maxEventsPerAthlete}).`
                    : "Chọn 1 nội dung thi đấu để đăng ký."}
                </p>
              </div>
            </div>

            {schema.events.length === 0 ? (
              <p className="rounded-xl border border-white/[.06] bg-[#041015] p-4 text-xs text-slate-400">
                Ban tổ chức chưa mở nội dung thi đấu nào cho giải này.
              </p>
            ) : (
              <div className="grid gap-3 sm:grid-cols-2">
                {schema.events.map((ev) => {
                  const selected = selectedEventIds.includes(ev.id);
                  const isFull = ev.remainingSlots !== null && ev.remainingSlots <= 0;
                  return (
                    <button
                      key={ev.id}
                      type="button"
                      disabled={isFull}
                      onClick={() => toggleEvent(ev)}
                      className={`rounded-xl border p-4 text-left transition ${
                        isFull
                          ? "cursor-not-allowed border-white/5 bg-[#041015]/40 opacity-50"
                          : selected
                            ? "border-cyan-400/70 bg-cyan-500/15 ring-1 ring-cyan-500/40"
                            : "border-white/10 bg-[#041015] hover:border-cyan-500/40"
                      }`}
                    >
                      <div className="flex items-center justify-between gap-2">
                        <b className="text-sm text-white">{ev.name}</b>
                        <span className="rounded bg-white/[.06] px-1.5 py-0.5 font-mono text-[10px] text-cyan-300">
                          {ev.eventCode}
                        </span>
                      </div>
                      <div className="mt-2 flex flex-wrap gap-1.5 text-[10px] font-semibold">
                        <span className="rounded-full bg-teal-500/15 px-2 py-0.5 text-teal-300">
                          {PARTICIPATION_TYPE_LABELS[ev.participationType]}
                        </span>
                        <span className="rounded-full bg-white/[.05] px-2 py-0.5 text-slate-300">
                          {GENDER_RULE_LABELS[ev.genderRule]}
                        </span>
                        {ev.remainingSlots !== null && (
                          <span
                            className={`rounded-full px-2 py-0.5 ${
                              isFull
                                ? "bg-rose-500/20 text-rose-300"
                                : "bg-amber-400/15 text-amber-300"
                            }`}
                          >
                            {isFull ? "Đã hết suất" : `Còn ${ev.remainingSlots}/${ev.maxEntries} suất`}
                          </span>
                        )}
                      </div>
                    </button>
                  );
                })}
              </div>
            )}
          </section>

          {/* Step 2: Contact info */}
          {selectedEvents.length > 0 && (
            <>
              <section className="rounded-2xl border border-white/[.08] bg-[#091a21] p-5">
                <h2 className="mb-3 text-sm font-bold text-white">2. Thông tin người đại diện liên hệ</h2>
                <div className="grid gap-3.5 sm:grid-cols-3">
                  <label className="block text-xs font-semibold text-slate-300">
                    Họ tên liên hệ <span className="text-rose-400">*</span>
                    <input
                      required
                      value={contactName}
                      onChange={(e) => setContactName(e.target.value)}
                      className="mt-1.5 h-10 w-full rounded-xl border border-white/10 bg-[#041015] px-3 text-xs text-white outline-none focus:border-cyan-500/60"
                    />
                  </label>
                  <label className="block text-xs font-semibold text-slate-300">
                    Email nhận thông báo <span className="text-rose-400">*</span>
                    <input
                      type="email"
                      required
                      value={contactEmail}
                      onChange={(e) => setContactEmail(e.target.value)}
                      className="mt-1.5 h-10 w-full rounded-xl border border-white/10 bg-[#041015] px-3 text-xs text-white outline-none focus:border-cyan-500/60"
                    />
                  </label>
                  <label className="block text-xs font-semibold text-slate-300">
                    Số điện thoại
                    <input
                      type="tel"
                      value={contactPhone}
                      onChange={(e) => setContactPhone(e.target.value)}
                      placeholder="0901234567"
                      className="mt-1.5 h-10 w-full rounded-xl border border-white/10 bg-[#041015] px-3 text-xs text-white outline-none focus:border-cyan-500/60"
                    />
                  </label>
                </div>
              </section>

              {/* Step 3: Primary Athlete Profile (Individual / Pair / Multi-Event) */}
              {needsPrimaryAthlete && (
                <AthleteProfileFields
                  title="3. Hồ sơ vận động viên chính"
                  subtitle="Dùng chung cho tất cả các nội dung cá nhân/đôi bạn đã chọn ở trên (bắt buộc có Email hoặc SĐT)."
                  value={primaryAthlete}
                  onChange={setPrimaryAthlete}
                  profileFields={fieldsByScope.ATHLETE_PROFILE}
                  requireEmailOrPhone={true}
                  requireGender={primaryRequiresGender}
                  idPrefix="primary-athlete"
                />
              )}

              {/* Step 4: Per-Event Specific Sections */}
              {selectedEvents.map((ev) => (
                <section
                  key={ev.id}
                  className="space-y-4 rounded-2xl border border-cyan-500/20 bg-[#091a21] p-5"
                >
                  <div className="flex flex-wrap items-center justify-between gap-2 border-b border-white/[.06] pb-3">
                    <div>
                      <h3 className="text-sm font-bold text-white">
                        Chi tiết nội dung: {ev.name} ({ev.eventCode})
                      </h3>
                      <p className="text-[11px] text-slate-400">
                        {PARTICIPATION_TYPE_LABELS[ev.participationType]} · {GENDER_RULE_LABELS[ev.genderRule]}
                      </p>
                    </div>
                  </div>

                  {ev.participationType === "TEAM" && teamsByEvent[ev.id] && (
                    <TeamRosterSection
                      event={ev}
                      value={teamsByEvent[ev.id]}
                      onChange={(next) =>
                        setTeamsByEvent((prev) => ({ ...prev, [ev.id]: next }))
                      }
                      teamFields={fieldsByScope.TEAM}
                      profileFields={fieldsByScope.ATHLETE_PROFILE}
                      participantFields={fieldsByScope.PARTICIPANT}
                      usesJerseyNumber={schema.usesJerseyNumber}
                      jerseyMin={schema.jerseyMin}
                      jerseyMax={schema.jerseyMax}
                      allowAnonymousMembers={!schema.allowMultiEventRegistration}
                    />
                  )}

                  {ev.participationType === "PAIR" && (
                    <div className="space-y-4">
                      {fieldsByScope.PARTICIPANT.length > 0 && (
                        <div className="rounded-xl border border-white/[.06] bg-[#041015] p-4">
                          <p className="mb-3 text-[11px] font-bold uppercase tracking-wider text-cyan-400">
                            Thông tin thi đấu VĐV chính trong nội dung {ev.name}
                          </p>
                          <DynamicFieldRenderer
                            fields={fieldsByScope.PARTICIPANT}
                            values={partAttrsByEvent[ev.id] || {}}
                            onChange={(k, v) =>
                              setPartAttrsByEvent((prev) => ({
                                ...prev,
                                [ev.id]: { ...(prev[ev.id] || {}), [k]: v },
                              }))
                            }
                            idPrefix={`ev-part-${ev.id}`}
                          />
                        </div>
                      )}

                      <AthleteProfileFields
                        title={`Thông tin đồng đội (Partner) — ${ev.name}`}
                        subtitle="Bắt buộc nhập Email hoặc SĐT của đồng đội để chống đăng ký trùng nội dung."
                        value={partnersByEvent[ev.id] || createBlankAthlete()}
                        onChange={(next) =>
                          setPartnersByEvent((prev) => ({ ...prev, [ev.id]: next }))
                        }
                        profileFields={fieldsByScope.ATHLETE_PROFILE}
                        requireEmailOrPhone={true}
                        requireGender={ev.genderRule !== "ANY"}
                        idPrefix={`partner-${ev.id}`}
                      />

                      {fieldsByScope.PARTICIPANT.length > 0 && (
                        <div className="rounded-xl border border-white/[.06] bg-[#041015] p-4">
                          <p className="mb-3 text-[11px] font-bold uppercase tracking-wider text-cyan-400">
                            Thông tin thi đấu của đồng đội
                          </p>
                          <DynamicFieldRenderer
                            fields={fieldsByScope.PARTICIPANT}
                            values={partnerPartAttrsByEvent[ev.id] || {}}
                            onChange={(k, v) =>
                              setPartnerPartAttrsByEvent((prev) => ({
                                ...prev,
                                [ev.id]: { ...(prev[ev.id] || {}), [k]: v },
                              }))
                            }
                            idPrefix={`ev-partner-part-${ev.id}`}
                          />
                        </div>
                      )}
                    </div>
                  )}

                  {ev.participationType === "INDIVIDUAL" && fieldsByScope.PARTICIPANT.length > 0 && (
                    <DynamicFieldRenderer
                      fields={fieldsByScope.PARTICIPANT}
                      values={partAttrsByEvent[ev.id] || {}}
                      onChange={(k, v) =>
                        setPartAttrsByEvent((prev) => ({
                          ...prev,
                          [ev.id]: { ...(prev[ev.id] || {}), [k]: v },
                        }))
                      }
                      idPrefix={`ind-part-${ev.id}`}
                    />
                  )}

                  {fieldsByScope.ENTRY.length > 0 && (
                    <div className="border-t border-white/[.06] pt-4">
                      <p className="mb-3 text-[11px] font-bold uppercase tracking-wider text-cyan-400">
                        Thông tin bổ sung cho nội dung {ev.name}
                      </p>
                      <DynamicFieldRenderer
                        fields={fieldsByScope.ENTRY}
                        values={entryAttrsByEvent[ev.id] || {}}
                        onChange={(k, v) =>
                          setEntryAttrsByEvent((prev) => ({
                            ...prev,
                            [ev.id]: { ...(prev[ev.id] || {}), [k]: v },
                          }))
                        }
                        idPrefix={`entry-${ev.id}`}
                      />
                    </div>
                  )}
                </section>
              ))}

              <div className="flex justify-end gap-3">
                <button
                  type="button"
                  onClick={handleClose}
                  className="rounded-xl border border-white/10 px-5 py-3 text-sm font-semibold text-slate-300 hover:text-white"
                >
                  Hủy
                </button>
                <button
                  type="submit"
                  disabled={submitting}
                  className="inline-flex items-center gap-2 rounded-xl bg-cyan-600 px-7 py-3 text-sm font-bold text-white shadow-lg shadow-cyan-950 hover:bg-cyan-500 disabled:opacity-60"
                >
                  {submitting && <Loader2 className="size-4 animate-spin" />}
                  Gửi hồ sơ đăng ký ({selectedEvents.length} nội dung)
                </button>
              </div>
            </>
          )}
        </form>
      )}
    </main>
  );
}
