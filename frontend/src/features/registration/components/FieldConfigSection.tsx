import axios from "axios";
import { useState } from "react";
import {
  AlertCircle,
  Archive,
  ArrowDown,
  ArrowUp,
  Edit3,
  Plus,
  SlidersHorizontal,
  Trash2,
} from "lucide-react";
import { FieldEditorModal } from "@/features/registration/components/FieldEditorModal";
import {
  deleteOrArchiveTournamentFieldApi,
  reorderTournamentFieldsApi,
  toggleTournamentFieldApi,
  type TournamentFieldConfig,
} from "@/features/registration/registrationConfigApi";
import {
  FIELD_DATA_TYPE_LABELS,
  FIELD_SCOPE_LABELS,
  type FieldScope,
  UNIQUE_SCOPE_LABELS,
} from "@/features/sport/sportApi";

interface FieldConfigSectionProps {
  tournamentId: string | number;
  fields: TournamentFieldConfig[];
  hasExistingRegistrations: boolean;
  onChanged: () => Promise<void>;
}

const SCOPE_FILTERS: Array<{ key: "ALL" | FieldScope; label: string }> = [
  { key: "ALL", label: "Tất cả" },
  { key: "ATHLETE_PROFILE", label: FIELD_SCOPE_LABELS.ATHLETE_PROFILE },
  { key: "PARTICIPANT", label: FIELD_SCOPE_LABELS.PARTICIPANT },
  { key: "TEAM", label: FIELD_SCOPE_LABELS.TEAM },
  { key: "ENTRY", label: FIELD_SCOPE_LABELS.ENTRY },
];

export function FieldConfigSection({
  tournamentId,
  fields,
  hasExistingRegistrations,
  onChanged,
}: FieldConfigSectionProps) {
  const [scopeFilter, setScopeFilter] = useState<"ALL" | FieldScope>("ALL");
  const [modalOpen, setModalOpen] = useState(false);
  const [editing, setEditing] = useState<TournamentFieldConfig | null>(null);
  const [actionError, setActionError] = useState<string | null>(null);
  const [busyId, setBusyId] = useState<number | null>(null);

  const visibleFields =
    scopeFilter === "ALL" ? fields : fields.filter((f) => f.scope === scopeFilter);

  const handleToggle = async (field: TournamentFieldConfig) => {
    setBusyId(field.id);
    setActionError(null);
    try {
      await toggleTournamentFieldApi(tournamentId, field.id, !field.enabled);
      await onChanged();
    } catch (err) {
      setActionError(
        axios.isAxiosError(err)
          ? (err.response?.data as { message?: string } | undefined)?.message ||
              "Không thể cập nhật trạng thái trường."
          : "Không thể cập nhật trạng thái trường."
      );
    } finally {
      setBusyId(null);
    }
  };

  const handleMove = async (index: number, direction: -1 | 1) => {
    const targetIdx = index + direction;
    if (targetIdx < 0 || targetIdx >= visibleFields.length) return;
    const reordered = [...visibleFields];
    const [moved] = reordered.splice(index, 1);
    reordered.splice(targetIdx, 0, moved);

    setBusyId(moved.id);
    setActionError(null);
    try {
      const items = reordered.map((f, idx) => ({
        fieldId: f.id,
        displayOrder: (idx + 1) * 10,
      }));
      await reorderTournamentFieldsApi(tournamentId, items);
      await onChanged();
    } catch (err) {
      setActionError(
        axios.isAxiosError(err)
          ? (err.response?.data as { message?: string } | undefined)?.message ||
              "Không thể sắp xếp lại thứ tự trường."
          : "Không thể sắp xếp lại thứ tự trường."
      );
    } finally {
      setBusyId(null);
    }
  };

  const handleDeleteOrArchive = async (field: TournamentFieldConfig) => {
    const confirmMsg = hasExistingRegistrations
      ? `Giải đấu đã có hồ sơ đăng ký. Trường "${field.label}" sẽ được LƯU TRỮ (ẩn khỏi form mới, giữ nguyên dữ liệu cũ). Tiếp tục?`
      : `Xóa vĩnh viễn trường "${field.label}" khỏi cấu hình giải đấu này?`;
    if (!window.confirm(confirmMsg)) return;

    setBusyId(field.id);
    setActionError(null);
    try {
      await deleteOrArchiveTournamentFieldApi(tournamentId, field.id);
      await onChanged();
    } catch (err) {
      setActionError(
        axios.isAxiosError(err)
          ? (err.response?.data as { message?: string } | undefined)?.message ||
              "Không thể xóa/lưu trữ trường."
          : "Không thể xóa/lưu trữ trường."
      );
    } finally {
      setBusyId(null);
    }
  };

  return (
    <section className="rounded-2xl border border-white/[.08] bg-[#091a21] p-6">
      <div className="mb-4 flex flex-wrap items-center justify-between gap-3">
        <div>
          <h3 className="flex items-center gap-2 text-base font-bold text-white">
            <SlidersHorizontal className="size-4 text-cyan-400" />
            Trường thông tin đăng ký động ({fields.length})
          </h3>
          <p className="mt-0.5 text-xs text-slate-400">
            Tùy chỉnh riêng cho giải đấu này: thêm trường mới, bật/tắt, đổi thứ tự mà không ảnh hưởng giải khác.
          </p>
        </div>
        <button
          type="button"
          onClick={() => {
            setEditing(null);
            setModalOpen(true);
          }}
          className="inline-flex items-center gap-1.5 rounded-xl bg-cyan-600 px-4 py-2 text-xs font-bold text-white hover:bg-cyan-500"
        >
          <Plus className="size-3.5" /> Thêm trường mới
        </button>
      </div>

      {/* Scope filter pills */}
      <div className="mb-4 flex flex-wrap gap-2">
        {SCOPE_FILTERS.map((sf) => (
          <button
            key={sf.key}
            type="button"
            onClick={() => setScopeFilter(sf.key)}
            className={`rounded-lg px-3 py-1.5 text-xs font-semibold transition ${
              scopeFilter === sf.key
                ? "bg-cyan-500/20 text-cyan-200 ring-1 ring-cyan-500/40"
                : "bg-[#041015] text-slate-400 hover:text-white"
            }`}
          >
            {sf.label}
          </button>
        ))}
      </div>

      {actionError && (
        <div className="mb-4 flex items-center gap-2 rounded-xl border border-rose-500/35 bg-rose-500/10 p-3 text-xs text-rose-200">
          <AlertCircle className="size-4 shrink-0 text-rose-400" />
          {actionError}
        </div>
      )}

      {visibleFields.length === 0 ? (
        <p className="rounded-xl border border-white/[.06] bg-[#041015] p-4 text-xs text-slate-400">
          Chưa có trường thông tin nào trong phạm vi này.
        </p>
      ) : (
        <div className="space-y-2.5">
          {visibleFields.map((field, idx) => (
            <div
              key={field.id}
              className={`flex flex-col justify-between gap-3 rounded-xl border p-3.5 sm:flex-row sm:items-center ${
                field.enabled
                  ? "border-white/[.08] bg-[#041015]"
                  : "border-white/[.04] bg-[#041015]/50 opacity-65"
              }`}
            >
              <div className="min-w-0">
                <div className="flex flex-wrap items-center gap-2">
                  <b className="text-sm text-white">{field.label}</b>
                  <span className="rounded bg-white/[.06] px-1.5 py-0.5 font-mono text-[10px] text-slate-300">
                    {field.fieldKey}
                  </span>
                  <span className="rounded-full border border-cyan-500/25 bg-cyan-500/10 px-2 py-0.5 text-[10px] font-semibold text-cyan-300">
                    {FIELD_SCOPE_LABELS[field.scope]}
                  </span>
                  {field.required && (
                    <span className="rounded-full bg-rose-500/15 px-2 py-0.5 text-[10px] font-bold text-rose-300">
                      Bắt buộc
                    </span>
                  )}
                  {field.uniqueScope !== "NONE" && (
                    <span className="rounded-full border border-amber-400/25 bg-amber-400/10 px-2 py-0.5 text-[10px] font-semibold text-amber-300">
                      {UNIQUE_SCOPE_LABELS[field.uniqueScope]}
                    </span>
                  )}
                </div>
                <p className="mt-1 text-[11px] text-slate-400">
                  Kiểu: <span className="text-slate-200">{FIELD_DATA_TYPE_LABELS[field.dataType]}</span>
                  {field.options.length > 0 && (
                    <> · Lựa chọn: <span className="text-slate-300">{field.options.join(", ")}</span></>
                  )}
                </p>
              </div>

              <div className="flex shrink-0 items-center gap-1.5">
                <button
                  type="button"
                  disabled={busyId === field.id || idx === 0}
                  onClick={() => void handleMove(idx, -1)}
                  title="Đưa lên trên"
                  className="rounded-lg border border-white/10 p-1.5 text-slate-400 hover:text-white disabled:opacity-30"
                >
                  <ArrowUp className="size-3.5" />
                </button>
                <button
                  type="button"
                  disabled={busyId === field.id || idx === visibleFields.length - 1}
                  onClick={() => void handleMove(idx, 1)}
                  title="Đưa xuống dưới"
                  className="rounded-lg border border-white/10 p-1.5 text-slate-400 hover:text-white disabled:opacity-30"
                >
                  <ArrowDown className="size-3.5" />
                </button>
                <button
                  type="button"
                  disabled={busyId === field.id}
                  onClick={() => void handleToggle(field)}
                  className={`rounded-lg border px-2.5 py-1.5 text-[11px] font-bold transition ${
                    field.enabled
                      ? "border-emerald-500/30 bg-emerald-500/10 text-emerald-300 hover:bg-emerald-500/20"
                      : "border-white/10 bg-white/[.03] text-slate-400 hover:text-white"
                  }`}
                >
                  {field.enabled ? "Đang bật" : "Đang tắt"}
                </button>
                <button
                  type="button"
                  disabled={busyId === field.id}
                  onClick={() => {
                    setEditing(field);
                    setModalOpen(true);
                  }}
                  title="Chỉnh sửa"
                  className="rounded-lg border border-white/10 p-1.5 text-slate-300 hover:border-cyan-400/40 hover:text-white"
                >
                  <Edit3 className="size-3.5" />
                </button>
                {!field.systemLocked && (
                  <button
                    type="button"
                    disabled={busyId === field.id}
                    onClick={() => void handleDeleteOrArchive(field)}
                    title={hasExistingRegistrations ? "Lưu trữ trường (Archive)" : "Xóa trường"}
                    className="inline-flex items-center gap-1 rounded-lg border border-rose-400/25 bg-rose-500/10 px-2 py-1.5 text-[11px] font-semibold text-rose-300 hover:bg-rose-500/20"
                  >
                    {hasExistingRegistrations ? (
                      <>
                        <Archive className="size-3.5" /> Lưu trữ
                      </>
                    ) : (
                      <Trash2 className="size-3.5" />
                    )}
                  </button>
                )}
              </div>
            </div>
          ))}
        </div>
      )}

      {modalOpen && (
        <FieldEditorModal
          tournamentId={tournamentId}
          editing={editing}
          hasExistingRegistrations={hasExistingRegistrations}
          defaultDisplayOrder={(fields.length + 1) * 10}
          onClose={() => setModalOpen(false)}
          onSaved={onChanged}
        />
      )}
    </section>
  );
}
