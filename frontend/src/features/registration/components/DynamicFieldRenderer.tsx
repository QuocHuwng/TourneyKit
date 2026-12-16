import type { TournamentFieldConfig } from "@/features/registration/registrationConfigApi";
import { UNIQUE_SCOPE_LABELS } from "@/features/sport/sportApi";

interface DynamicFieldRendererProps {
  fields: TournamentFieldConfig[];
  values: Record<string, unknown>;
  onChange: (fieldKey: string, value: unknown) => void;
  idPrefix: string;
  excludeKeys?: string[];
  compact?: boolean;
}

export function DynamicFieldRenderer({
  fields,
  values,
  onChange,
  idPrefix,
  excludeKeys = [],
  compact = false,
}: DynamicFieldRendererProps) {
  const visible = fields.filter(
    (f) => f.enabled && !f.archived && !excludeKeys.includes(f.fieldKey)
  );
  if (visible.length === 0) return null;

  return (
    <div className={`grid gap-3.5 ${compact ? "sm:grid-cols-2 lg:grid-cols-3" : "sm:grid-cols-2"}`}>
      {visible.map((field) => {
        const val = values[field.fieldKey];
        const minRule =
          typeof field.validationRules?.min === "number" ? field.validationRules.min : undefined;
        const maxRule =
          typeof field.validationRules?.max === "number" ? field.validationRules.max : undefined;
        const maxLen =
          typeof field.validationRules?.maxLength === "number"
            ? field.validationRules.maxLength
            : undefined;
        const inputId = `${idPrefix}-${field.fieldKey}`;

        return (
          <div
            key={field.id}
            className={
              field.dataType === "MULTI_SELECT" || field.dataType === "RADIO"
                ? "sm:col-span-2"
                : ""
            }
          >
            <label htmlFor={inputId} className="block text-xs font-semibold text-slate-300">
              <span>
                {field.label}
                {field.required && <span className="text-rose-400"> *</span>}
              </span>
              {field.uniqueScope !== "NONE" && (
                <span className="ml-2 rounded bg-amber-400/10 px-1.5 py-0.5 text-[9px] font-semibold text-amber-300">
                  {UNIQUE_SCOPE_LABELS[field.uniqueScope]}
                </span>
              )}
            </label>

            {field.dataType === "TEXT" && (
              <input
                id={inputId}
                type="text"
                required={field.required}
                maxLength={maxLen}
                value={typeof val === "string" ? val : val !== undefined && val !== null ? String(val) : ""}
                onChange={(e) => onChange(field.fieldKey, e.target.value)}
                placeholder={`Nhập ${field.label.toLowerCase()}...`}
                className="mt-1.5 h-10 w-full rounded-xl border border-white/10 bg-[#041015] px-3 text-xs text-white outline-none focus:border-cyan-500/60"
              />
            )}

            {field.dataType === "NUMBER" && (
              <input
                id={inputId}
                type="number"
                required={field.required}
                min={minRule}
                max={maxRule}
                value={val !== undefined && val !== null ? String(val) : ""}
                onChange={(e) =>
                  onChange(field.fieldKey, e.target.value === "" ? "" : Number(e.target.value))
                }
                placeholder={
                  minRule !== undefined && maxRule !== undefined
                    ? `${minRule} – ${maxRule}`
                    : `Nhập ${field.label.toLowerCase()}`
                }
                className="mt-1.5 h-10 w-full rounded-xl border border-white/10 bg-[#041015] px-3 text-xs text-white outline-none focus:border-cyan-500/60"
              />
            )}

            {field.dataType === "DATE" && (
              <input
                id={inputId}
                type="date"
                required={field.required}
                value={typeof val === "string" ? val : ""}
                onChange={(e) => onChange(field.fieldKey, e.target.value)}
                className="mt-1.5 h-10 w-full rounded-xl border border-white/10 bg-[#041015] px-3 text-xs text-white outline-none focus:border-cyan-500/60"
              />
            )}

            {field.dataType === "SELECT" && (
              <select
                id={inputId}
                required={field.required}
                value={typeof val === "string" ? val : ""}
                onChange={(e) => onChange(field.fieldKey, e.target.value)}
                className="mt-1.5 h-10 w-full rounded-xl border border-white/10 bg-[#041015] px-3 text-xs text-white outline-none focus:border-cyan-500/60"
              >
                <option value="">-- Chọn {field.label.toLowerCase()} --</option>
                {field.options.map((opt) => (
                  <option key={opt} value={opt}>
                    {opt}
                  </option>
                ))}
              </select>
            )}

            {field.dataType === "RADIO" && (
              <div className="mt-2 flex flex-wrap gap-2">
                {field.options.map((opt) => {
                  const checked = val === opt;
                  return (
                    <label
                      key={opt}
                      className={`inline-flex cursor-pointer items-center gap-2 rounded-xl border px-3 py-2 text-xs font-semibold transition ${
                        checked
                          ? "border-cyan-500/60 bg-cyan-500/15 text-white"
                          : "border-white/10 bg-[#041015] text-slate-300 hover:border-white/25"
                      }`}
                    >
                      <input
                        type="radio"
                        name={inputId}
                        value={opt}
                        required={field.required}
                        checked={checked}
                        onChange={() => onChange(field.fieldKey, opt)}
                        className="accent-cyan-500"
                      />
                      {opt}
                    </label>
                  );
                })}
              </div>
            )}

            {field.dataType === "MULTI_SELECT" && (
              <div className="mt-2 flex flex-wrap gap-2">
                {field.options.map((opt) => {
                  const list = Array.isArray(val) ? (val as string[]) : [];
                  const checked = list.includes(opt);
                  return (
                    <label
                      key={opt}
                      className={`inline-flex cursor-pointer items-center gap-2 rounded-xl border px-3 py-2 text-xs font-semibold transition ${
                        checked
                          ? "border-cyan-500/60 bg-cyan-500/15 text-white"
                          : "border-white/10 bg-[#041015] text-slate-300 hover:border-white/25"
                      }`}
                    >
                      <input
                        type="checkbox"
                        checked={checked}
                        onChange={() => {
                          const next = checked
                            ? list.filter((item) => item !== opt)
                            : [...list, opt];
                          onChange(field.fieldKey, next);
                        }}
                        className="accent-cyan-500"
                      />
                      {opt}
                    </label>
                  );
                })}
              </div>
            )}

            {field.dataType === "BOOLEAN" && (
              <label className="mt-2 inline-flex cursor-pointer items-center gap-2 text-xs text-slate-200">
                <input
                  id={inputId}
                  type="checkbox"
                  checked={Boolean(val)}
                  onChange={(e) => onChange(field.fieldKey, e.target.checked)}
                  className="size-4 accent-cyan-500"
                />
                Có / Xác nhận
              </label>
            )}
          </div>
        );
      })}
    </div>
  );
}
