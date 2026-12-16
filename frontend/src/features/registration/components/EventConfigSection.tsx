import axios from "axios";
import { useState } from "react";
import { AlertCircle, Edit3, Loader2, Plus, Trophy, X } from "lucide-react";
import {
  createTournamentEventApi,
  type TournamentEventConfig,
  updateTournamentEventApi,
  type UpsertTournamentEventPayload,
} from "@/features/registration/registrationConfigApi";
import {
  GENDER_RULE_LABELS,
  type GenderRule,
  PARTICIPATION_TYPE_LABELS,
  type ParticipationType,
} from "@/features/sport/sportApi";

interface EventConfigSectionProps {
  tournamentId: string | number;
  events: TournamentEventConfig[];
  supportedParticipationTypes: ParticipationType[];
  onChanged: () => Promise<void>;
}

const ALL_PARTICIPATION_TYPES: ParticipationType[] = ["INDIVIDUAL", "PAIR", "TEAM"];
const ALL_GENDER_RULES: GenderRule[] = ["ANY", "MALE_ONLY", "FEMALE_ONLY", "MIXED"];

export function EventConfigSection({
  tournamentId,
  events,
  supportedParticipationTypes,
  onChanged,
}: EventConfigSectionProps) {
  const allowedTypes =
    supportedParticipationTypes.length > 0 ? supportedParticipationTypes : ALL_PARTICIPATION_TYPES;

  const [modalOpen, setModalOpen] = useState(false);
  const [editing, setEditing] = useState<TournamentEventConfig | null>(null);
  const [saving, setSaving] = useState(false);
  const [error, setError] = useState<string | null>(null);

  const [eventCode, setEventCode] = useState("");
  const [name, setName] = useState("");
  const [participationType, setParticipationType] = useState<ParticipationType>(allowedTypes[0]);
  const [genderRule, setGenderRule] = useState<GenderRule>("ANY");
  const [minParticipants, setMinParticipants] = useState(1);
  const [maxParticipants, setMaxParticipants] = useState(1);
  const [maxEntries, setMaxEntries] = useState<string>("");
  const [displayOrder, setDisplayOrder] = useState(1);
  const [active, setActive] = useState(true);

  const openCreate = () => {
    const defaultType = allowedTypes[0];
    setEditing(null);
    setEventCode("");
    setName("");
    setParticipationType(defaultType);
    setGenderRule("ANY");
    setMinParticipants(defaultType === "TEAM" ? 5 : defaultType === "PAIR" ? 2 : 1);
    setMaxParticipants(defaultType === "TEAM" ? 15 : defaultType === "PAIR" ? 2 : 1);
    setMaxEntries("");
    setDisplayOrder(events.length + 1);
    setActive(true);
    setError(null);
    setModalOpen(true);
  };

  const openEdit = (ev: TournamentEventConfig) => {
    setEditing(ev);
    setEventCode(ev.eventCode);
    setName(ev.name);
    setParticipationType(ev.participationType);
    setGenderRule(ev.genderRule);
    setMinParticipants(ev.minParticipants);
    setMaxParticipants(ev.maxParticipants);
    setMaxEntries(ev.maxEntries !== null ? String(ev.maxEntries) : "");
    setDisplayOrder(ev.displayOrder);
    setActive(ev.active);
    setError(null);
    setModalOpen(true);
  };

  const handleTypeChange = (nextType: ParticipationType) => {
    setParticipationType(nextType);
    if (nextType === "INDIVIDUAL") {
      setMinParticipants(1);
      setMaxParticipants(1);
    } else if (nextType === "PAIR") {
      setMinParticipants(2);
      setMaxParticipants(2);
    } else if (minParticipants < 2) {
      setMinParticipants(5);
      setMaxParticipants(15);
    }
  };

  const handleSubmit = async (e: React.FormEvent) => {
    e.preventDefault();
    setSaving(true);
    setError(null);
    try {
      const payload: UpsertTournamentEventPayload = {
        eventCode: eventCode.trim().toUpperCase(),
        name: name.trim(),
        participationType,
        genderRule,
        minParticipants,
        maxParticipants,
        maxEntries: maxEntries.trim() ? Number(maxEntries) : null,
        displayOrder,
        active,
      };
      if (editing) {
        await updateTournamentEventApi(tournamentId, editing.id, payload);
      } else {
        await createTournamentEventApi(tournamentId, payload);
      }
      setModalOpen(false);
      await onChanged();
    } catch (err) {
      if (axios.isAxiosError(err)) {
        const msg = (err.response?.data as { message?: string } | undefined)?.message;
        setError(msg || "Không thể lưu nội dung thi đấu.");
      } else {
        setError("Có lỗi xảy ra khi lưu nội dung thi đấu.");
      }
    } finally {
      setSaving(false);
    }
  };

  return (
    <section className="rounded-2xl border border-white/[.08] bg-[#091a21] p-6">
      <div className="mb-4 flex flex-wrap items-center justify-between gap-3">
        <div>
          <h3 className="flex items-center gap-2 text-base font-bold text-white">
            <Trophy className="size-4 text-cyan-400" />
            Nội dung thi đấu ({events.length})
          </h3>
          <p className="mt-0.5 text-xs text-slate-400">
            Mỗi nội dung quyết định hình thức tham gia (Cá nhân / Đôi / Đội), giới tính và giới hạn suất đăng ký.
          </p>
        </div>
        <button
          type="button"
          onClick={openCreate}
          className="inline-flex items-center gap-1.5 rounded-xl bg-cyan-600 px-4 py-2 text-xs font-bold text-white hover:bg-cyan-500"
        >
          <Plus className="size-3.5" /> Thêm nội dung
        </button>
      </div>

      {events.length === 0 ? (
        <p className="rounded-xl border border-white/[.06] bg-[#041015] p-4 text-xs text-slate-400">
          Chưa có nội dung thi đấu nào. Bạn có thể bấm "Đồng bộ từ mẫu môn" hoặc "Thêm nội dung".
        </p>
      ) : (
        <div className="grid gap-3 md:grid-cols-2 xl:grid-cols-3">
          {events.map((ev) => (
            <div
              key={ev.id}
              className={`rounded-xl border p-4 ${
                ev.active
                  ? "border-white/[.08] bg-[#041015]"
                  : "border-white/[.04] bg-[#041015]/50 opacity-70"
              }`}
            >
              <div className="flex items-start justify-between gap-2">
                <div>
                  <div className="flex items-center gap-2">
                    <span className="rounded bg-cyan-500/15 px-1.5 py-0.5 font-mono text-[10px] font-bold text-cyan-300">
                      {ev.eventCode}
                    </span>
                    <b className="text-sm text-white">{ev.name}</b>
                  </div>
                  <div className="mt-2 flex flex-wrap gap-1.5 text-[10px] font-semibold">
                    <span className="rounded-full border border-teal-400/25 bg-teal-500/10 px-2 py-0.5 text-teal-300">
                      {PARTICIPATION_TYPE_LABELS[ev.participationType]}
                    </span>
                    <span className="rounded-full border border-white/10 bg-white/[.04] px-2 py-0.5 text-slate-300">
                      {GENDER_RULE_LABELS[ev.genderRule]}
                    </span>
                    <span className="rounded-full border border-white/10 bg-white/[.04] px-2 py-0.5 text-slate-300">
                      {ev.minParticipants === ev.maxParticipants
                        ? `${ev.minParticipants} VĐV`
                        : `${ev.minParticipants}–${ev.maxParticipants} VĐV`}
                    </span>
                    {ev.maxEntries !== null && (
                      <span className="rounded-full border border-amber-400/25 bg-amber-400/10 px-2 py-0.5 text-amber-300">
                        Tối đa {ev.maxEntries} suất
                      </span>
                    )}
                    {!ev.active && (
                      <span className="rounded-full bg-slate-700/60 px-2 py-0.5 text-slate-300">
                        Đã đóng
                      </span>
                    )}
                  </div>
                </div>
                <button
                  type="button"
                  onClick={() => openEdit(ev)}
                  title="Chỉnh sửa nội dung"
                  className="rounded-lg border border-white/10 p-1.5 text-slate-400 hover:border-cyan-400/40 hover:text-white"
                >
                  <Edit3 className="size-3.5" />
                </button>
              </div>
            </div>
          ))}
        </div>
      )}

      {modalOpen && (
        <div className="fixed inset-0 z-50 flex items-center justify-center bg-black/70 p-4 backdrop-blur-xs">
          <div className="w-full max-w-lg rounded-2xl border border-white/10 bg-[#091a21] p-6 shadow-2xl">
            <div className="mb-4 flex items-center justify-between">
              <h4 className="text-base font-bold text-white">
                {editing ? "Chỉnh sửa nội dung thi đấu" : "Thêm nội dung thi đấu mới"}
              </h4>
              <button
                type="button"
                onClick={() => setModalOpen(false)}
                className="rounded-lg p-1 text-slate-400 hover:bg-white/5 hover:text-white"
              >
                <X className="size-4" />
              </button>
            </div>

            {error && (
              <div className="mb-4 flex items-center gap-2 rounded-xl border border-rose-500/35 bg-rose-500/10 p-3 text-xs text-rose-200">
                <AlertCircle className="size-4 shrink-0 text-rose-400" />
                {error}
              </div>
            )}

            <form onSubmit={handleSubmit} className="space-y-4">
              <div className="grid gap-3 sm:grid-cols-2">
                <label className="block text-xs font-semibold text-slate-300">
                  Mã nội dung *
                  <input
                    required
                    value={eventCode}
                    onChange={(e) => setEventCode(e.target.value)}
                    placeholder="VD: MS, MD_U30, OPEN_TEAM"
                    className="mt-1 h-10 w-full rounded-xl border border-white/10 bg-[#041015] px-3 font-mono text-xs text-white uppercase outline-none focus:border-cyan-500/60"
                  />
                </label>
                <label className="block text-xs font-semibold text-slate-300">
                  Tên nội dung *
                  <input
                    required
                    value={name}
                    onChange={(e) => setName(e.target.value)}
                    placeholder="VD: Đôi nam U30"
                    className="mt-1 h-10 w-full rounded-xl border border-white/10 bg-[#041015] px-3 text-xs text-white outline-none focus:border-cyan-500/60"
                  />
                </label>
              </div>

              <div className="grid gap-3 sm:grid-cols-2">
                <label className="block text-xs font-semibold text-slate-300">
                  Hình thức tham gia *
                  <select
                    value={participationType}
                    onChange={(e) => handleTypeChange(e.target.value as ParticipationType)}
                    className="mt-1 h-10 w-full rounded-xl border border-white/10 bg-[#041015] px-3 text-xs text-white outline-none"
                  >
                    {allowedTypes.map((t) => (
                      <option key={t} value={t}>
                        {PARTICIPATION_TYPE_LABELS[t]}
                      </option>
                    ))}
                  </select>
                </label>
                <label className="block text-xs font-semibold text-slate-300">
                  Quy định giới tính
                  <select
                    value={genderRule}
                    onChange={(e) => setGenderRule(e.target.value as GenderRule)}
                    className="mt-1 h-10 w-full rounded-xl border border-white/10 bg-[#041015] px-3 text-xs text-white outline-none"
                  >
                    {ALL_GENDER_RULES.map((g) => (
                      <option key={g} value={g}>
                        {GENDER_RULE_LABELS[g]}
                      </option>
                    ))}
                  </select>
                </label>
              </div>

              <div className="grid gap-3 sm:grid-cols-3">
                <label className="block text-xs font-semibold text-slate-300">
                  Tối thiểu VĐV
                  <input
                    type="number"
                    min={1}
                    max={50}
                    disabled={participationType !== "TEAM"}
                    value={minParticipants}
                    onChange={(e) => setMinParticipants(Number(e.target.value))}
                    className="mt-1 h-10 w-full rounded-xl border border-white/10 bg-[#041015] px-3 text-xs text-white disabled:opacity-50"
                  />
                </label>
                <label className="block text-xs font-semibold text-slate-300">
                  Tối đa VĐV
                  <input
                    type="number"
                    min={1}
                    max={50}
                    disabled={participationType !== "TEAM"}
                    value={maxParticipants}
                    onChange={(e) => setMaxParticipants(Number(e.target.value))}
                    className="mt-1 h-10 w-full rounded-xl border border-white/10 bg-[#041015] px-3 text-xs text-white disabled:opacity-50"
                  />
                </label>
                <label className="block text-xs font-semibold text-slate-300">
                  Giới hạn suất (tùy chọn)
                  <input
                    type="number"
                    min={2}
                    max={10000}
                    value={maxEntries}
                    onChange={(e) => setMaxEntries(e.target.value)}
                    placeholder="Không giới hạn"
                    className="mt-1 h-10 w-full rounded-xl border border-white/10 bg-[#041015] px-3 text-xs text-white"
                  />
                </label>
              </div>

              <label className="flex cursor-pointer items-center gap-2 text-xs text-slate-300">
                <input
                  type="checkbox"
                  checked={active}
                  onChange={(e) => setActive(e.target.checked)}
                  className="size-4 accent-cyan-500"
                />
                Đang mở đăng ký cho nội dung này
              </label>

              <div className="flex justify-end gap-2 pt-2">
                <button
                  type="button"
                  onClick={() => setModalOpen(false)}
                  className="rounded-xl border border-white/10 px-4 py-2 text-xs font-semibold text-slate-300 hover:text-white"
                >
                  Hủy
                </button>
                <button
                  type="submit"
                  disabled={saving}
                  className="inline-flex items-center gap-1.5 rounded-xl bg-cyan-600 px-5 py-2 text-xs font-bold text-white hover:bg-cyan-500 disabled:opacity-60"
                >
                  {saving && <Loader2 className="size-3.5 animate-spin" />}
                  {editing ? "Lưu thay đổi" : "Tạo nội dung"}
                </button>
              </div>
            </form>
          </div>
        </div>
      )}
    </section>
  );
}
