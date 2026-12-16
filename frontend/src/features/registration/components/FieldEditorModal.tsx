import axios from "axios";
import { useEffect, useState } from "react";
import { AlertCircle, Loader2, Lock, X } from "lucide-react";
import {
  createTournamentFieldApi,
  type TournamentFieldConfig,
  updateTournamentFieldApi,
} from "@/features/registration/registrationConfigApi";
import {
  FIELD_DATA_TYPE_LABELS,
  FIELD_SCOPE_LABELS,
  type FieldDataType,
  type FieldScope,
  UNIQUE_SCOPE_LABELS,
  type UniqueScope,
} from "@/features/sport/sportApi";

interface FieldEditorModalProps {
  tournamentId: string | number;
  editing: TournamentFieldConfig | null;
  hasExistingRegistrations: boolean;
  defaultDisplayOrder: number;
  onClose: () => void;
  onSaved: () => Promise<void>;
}

const SCOPES: FieldScope[] = ["ATHLETE_PROFILE", "PARTICIPANT", "TEAM", "ENTRY"];
const DATA_TYPES: FieldDataType[] = [
  "TEXT",
  "NUMBER",
  "SELECT",
  "MULTI_SELECT",
  "RADIO",
  "DATE",
  "BOOLEAN",
];
const UNIQUE_SCOPES: UniqueScope[] = ["NONE", "TEAM", "EVENT", "TOURNAMENT"];

export function FieldEditorModal({
  tournamentId,
  editing,
  hasExistingRegistrations,
  defaultDisplayOrder,
  onClose,
  onSaved,
}: FieldEditorModalProps) {
  const [scope, setScope] = useState<FieldScope>(editing?.scope ?? "ATHLETE_PROFILE");
  const [fieldKey, setFieldKey] = useState(editing?.fieldKey ?? "");
  const [label, setLabel] = useState(editing?.label ?? "");
  const [dataType, setDataType] = useState<FieldDataType>(editing?.dataType ?? "TEXT");
  const [required, setRequired] = useState(editing?.required ?? false);
  const [uniqueScope, setUniqueScope] = useState<UniqueScope>(editing?.uniqueScope ?? "NONE");
  const [optionsText, setOptionsText] = useState(editing?.options?.join("\n") ?? "");
  const [minVal, setMinVal] = useState(
    editing?.validationRules?.min !== undefined ? String(editing.validationRules.min) : ""
  );
  const [maxVal, setMaxVal] = useState(
    editing?.validationRules?.max !== undefined ? String(editing.validationRules.max) : ""
  );
  const [maxLength, setMaxLength] = useState(
    editing?.validationRules?.maxLength !== undefined
      ? String(editing.validationRules.maxLength)
      : ""
  );
  const [displayOrder, setDisplayOrder] = useState(editing?.displayOrder ?? defaultDisplayOrder);

  const [saving, setSaving] = useState(false);
  const [error, setError] = useState<string | null>(null);

  const needsOptions = dataType === "SELECT" || dataType === "MULTI_SELECT" || dataType === "RADIO";
  const uniqueDisallowedForType = dataType === "BOOLEAN" || dataType === "MULTI_SELECT";
  const teamUniqueAllowed = scope === "PARTICIPANT" || scope === "ATHLETE_PROFILE";
  const lockTypeAndScope = Boolean(editing && hasExistingRegistrations);

  useEffect(() => {
    if (uniqueDisallowedForType && uniqueScope !== "NONE") {
      setUniqueScope("NONE");
    } else if (uniqueScope === "TEAM" && !teamUniqueAllowed) {
      setUniqueScope("NONE");
    }
  }, [dataType, scope, uniqueDisallowedForType, teamUniqueAllowed, uniqueScope]);

  const handleSubmit = async (e: React.FormEvent) => {
    e.preventDefault();
    setSaving(true);
    setError(null);

    try {
      const parsedOptions = needsOptions
        ? optionsText
            .split("\n")
            .map((s) => s.trim())
            .filter(Boolean)
        : undefined;

      const validationRules: Record<string, unknown> = {};
      if (dataType === "NUMBER") {
        if (minVal.trim() !== "") validationRules.min = Number(minVal);
        if (maxVal.trim() !== "") validationRules.max = Number(maxVal);
      }
      if (dataType === "TEXT" && maxLength.trim() !== "") {
        validationRules.maxLength = Number(maxLength);
      }

      if (editing) {
        await updateTournamentFieldApi(tournamentId, editing.id, {
          scope: lockTypeAndScope ? undefined : scope,
          label: label.trim(),
          dataType: lockTypeAndScope ? undefined : dataType,
          required,
          uniqueScope,
          options: parsedOptions,
          validationRules: Object.keys(validationRules).length > 0 ? validationRules : undefined,
          displayOrder,
        });
      } else {
        await createTournamentFieldApi(tournamentId, {
          scope,
          fieldKey: fieldKey.trim().toLowerCase(),
          label: label.trim(),
          dataType,
          required,
          enabled: true,
          uniqueScope,
          options: parsedOptions,
          validationRules: Object.keys(validationRules).length > 0 ? validationRules : undefined,
          displayOrder,
        });
      }
      await onSaved();
      onClose();
    } catch (err) {
      if (axios.isAxiosError(err)) {
        const msg = (err.response?.data as { message?: string } | undefined)?.message;
        setError(msg || "Không thể lưu trường đăng ký.");
      } else {
        setError("Có lỗi xảy ra khi lưu trường đăng ký.");
      }
    } finally {
      setSaving(false);
    }
  };

  return (
    <div className="fixed inset-0 z-50 flex items-center justify-center bg-black/70 p-4 backdrop-blur-xs">
      <div className="max-h-[90vh] w-full max-w-xl overflow-y-auto rounded-2xl border border-white/10 bg-[#091a21] p-6 shadow-2xl">
        <div className="mb-4 flex items-center justify-between">
          <h4 className="text-base font-bold text-white">
            {editing ? `Chỉnh sửa trường: ${editing.label}` : "Thêm trường thông tin đăng ký mới"}
          </h4>
          <button
            type="button"
            onClick={onClose}
            className="rounded-lg p-1 text-slate-400 hover:bg-white/5 hover:text-white"
          >
            <X className="size-4" />
          </button>
        </div>

        {lockTypeAndScope && (
          <div className="mb-4 flex items-start gap-2 rounded-xl border border-amber-400/30 bg-amber-400/10 p-3 text-xs text-amber-200">
            <Lock className="mt-0.5 size-4 shrink-0 text-amber-300" />
            <span>
              Giải đấu đã có hồ sơ đăng ký. Để bảo toàn dữ liệu cũ, hệ thống khóa thay đổi{" "}
              <b>Phạm vi (Scope)</b> và <b>Kiểu dữ liệu (DataType)</b>.
            </span>
          </div>
        )}

        {error && (
          <div className="mb-4 flex items-center gap-2 rounded-xl border border-rose-500/35 bg-rose-500/10 p-3 text-xs text-rose-200">
            <AlertCircle className="size-4 shrink-0 text-rose-400" />
            {error}
          </div>
        )}

        <form onSubmit={handleSubmit} className="space-y-4">
          <div className="grid gap-3 sm:grid-cols-2">
            <label className="block text-xs font-semibold text-slate-300">
              Tên hiển thị *
              <input
                required
                value={label}
                onChange={(e) => setLabel(e.target.value)}
                placeholder="VD: Mã sinh viên, Size áo"
                className="mt-1 h-10 w-full rounded-xl border border-white/10 bg-[#041015] px-3 text-xs text-white outline-none focus:border-cyan-500/60"
              />
            </label>
            <label className="block text-xs font-semibold text-slate-300">
              Mã trường (fieldKey) *
              <input
                required
                disabled={Boolean(editing)}
                value={fieldKey}
                onChange={(e) => setFieldKey(e.target.value)}
                placeholder="vd: student_code (a-z, 0-9, _)"
                className="mt-1 h-10 w-full rounded-xl border border-white/10 bg-[#041015] px-3 font-mono text-xs text-white lowercase outline-none disabled:opacity-50"
              />
            </label>
          </div>

          <div className="grid gap-3 sm:grid-cols-2">
            <label className="block text-xs font-semibold text-slate-300">
              Phạm vi áp dụng (Scope) *
              <select
                disabled={lockTypeAndScope}
                value={scope}
                onChange={(e) => setScope(e.target.value as FieldScope)}
                className="mt-1 h-10 w-full rounded-xl border border-white/10 bg-[#041015] px-3 text-xs text-white outline-none disabled:opacity-50"
              >
                {SCOPES.map((s) => (
                  <option key={s} value={s}>
                    {FIELD_SCOPE_LABELS[s]} ({s})
                  </option>
                ))}
              </select>
            </label>
            <label className="block text-xs font-semibold text-slate-300">
              Kiểu dữ liệu *
              <select
                disabled={lockTypeAndScope}
                value={dataType}
                onChange={(e) => setDataType(e.target.value as FieldDataType)}
                className="mt-1 h-10 w-full rounded-xl border border-white/10 bg-[#041015] px-3 text-xs text-white outline-none disabled:opacity-50"
              >
                {DATA_TYPES.map((dt) => (
                  <option key={dt} value={dt}>
                    {FIELD_DATA_TYPE_LABELS[dt]}
                  </option>
                ))}
              </select>
            </label>
          </div>

          <div className="grid gap-3 sm:grid-cols-2">
            <label className="block text-xs font-semibold text-slate-300">
              Ràng buộc không trùng (Unique Scope)
              <select
                disabled={uniqueDisallowedForType}
                value={uniqueScope}
                onChange={(e) => setUniqueScope(e.target.value as UniqueScope)}
                className="mt-1 h-10 w-full rounded-xl border border-white/10 bg-[#041015] px-3 text-xs text-white outline-none disabled:opacity-50"
              >
                {UNIQUE_SCOPES.map((us) => (
                  <option key={us} value={us} disabled={us === "TEAM" && !teamUniqueAllowed}>
                    {UNIQUE_SCOPE_LABELS[us]}
                  </option>
                ))}
              </select>
            </label>
            <label className="block text-xs font-semibold text-slate-300">
              Thứ tự hiển thị
              <input
                type="number"
                min={0}
                value={displayOrder}
                onChange={(e) => setDisplayOrder(Number(e.target.value))}
                className="mt-1 h-10 w-full rounded-xl border border-white/10 bg-[#041015] px-3 text-xs text-white"
              />
            </label>
          </div>

          {needsOptions && (
            <label className="block text-xs font-semibold text-slate-300">
              Danh sách lựa chọn (mỗi lựa chọn 1 dòng) *
              <textarea
                rows={4}
                required
                value={optionsText}
                onChange={(e) => setOptionsText(e.target.value)}
                placeholder={"Tay phải\nTay trái"}
                className="mt-1 w-full rounded-xl border border-white/10 bg-[#041015] p-3 text-xs text-white outline-none focus:border-cyan-500/60"
              />
            </label>
          )}

          {dataType === "NUMBER" && (
            <div className="grid gap-3 sm:grid-cols-2">
              <label className="block text-xs font-semibold text-slate-300">
                Giá trị nhỏ nhất (min)
                <input
                  type="number"
                  value={minVal}
                  onChange={(e) => setMinVal(e.target.value)}
                  className="mt-1 h-10 w-full rounded-xl border border-white/10 bg-[#041015] px-3 text-xs text-white"
                />
              </label>
              <label className="block text-xs font-semibold text-slate-300">
                Giá trị lớn nhất (max)
                <input
                  type="number"
                  value={maxVal}
                  onChange={(e) => setMaxVal(e.target.value)}
                  className="mt-1 h-10 w-full rounded-xl border border-white/10 bg-[#041015] px-3 text-xs text-white"
                />
              </label>
            </div>
          )}

          {dataType === "TEXT" && (
            <label className="block text-xs font-semibold text-slate-300">
              Độ dài tối đa (maxLength)
              <input
                type="number"
                min={1}
                max={500}
                value={maxLength}
                onChange={(e) => setMaxLength(e.target.value)}
                placeholder="VD: 100"
                className="mt-1 h-10 w-full rounded-xl border border-white/10 bg-[#041015] px-3 text-xs text-white"
              />
            </label>
          )}

          <label className="flex cursor-pointer items-center gap-2 text-xs text-slate-300">
            <input
              type="checkbox"
              checked={required}
              onChange={(e) => setRequired(e.target.checked)}
              className="size-4 accent-cyan-500"
            />
            Bắt buộc người đăng ký phải nhập trường này
          </label>

          <div className="flex justify-end gap-2 pt-2">
            <button
              type="button"
              onClick={onClose}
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
              {editing ? "Lưu thay đổi" : "Thêm trường"}
            </button>
          </div>
        </form>
      </div>
    </div>
  );
}
