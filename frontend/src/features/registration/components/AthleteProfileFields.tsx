import { DynamicFieldRenderer } from "@/features/registration/components/DynamicFieldRenderer";
import type { TournamentFieldConfig } from "@/features/registration/registrationConfigApi";

export interface AthleteFormState {
  fullName: string;
  email: string;
  phone: string;
  gender: string;
  dateOfBirth: string;
  profileAttributes: Record<string, unknown>;
}

interface AthleteProfileFieldsProps {
  title: string;
  subtitle?: string;
  value: AthleteFormState;
  onChange: (next: AthleteFormState) => void;
  profileFields: TournamentFieldConfig[];
  requireEmailOrPhone: boolean;
  requireGender: boolean;
  idPrefix: string;
}

export function AthleteProfileFields({
  title,
  subtitle,
  value,
  onChange,
  profileFields,
  requireEmailOrPhone,
  requireGender,
  idPrefix,
}: AthleteProfileFieldsProps) {
  const update = <K extends keyof AthleteFormState>(key: K, nextVal: AthleteFormState[K]) => {
    onChange({ ...value, [key]: nextVal });
  };

  return (
    <div className="space-y-4 rounded-2xl border border-white/[.08] bg-[#091a21] p-5">
      <div>
        <h3 className="text-sm font-bold text-white">{title}</h3>
        {subtitle && <p className="mt-0.5 text-xs text-slate-400">{subtitle}</p>}
      </div>

      <div className="grid gap-3.5 sm:grid-cols-2">
        <label className="block text-xs font-semibold text-slate-300">
          Họ và tên <span className="text-rose-400">*</span>
          <input
            required
            value={value.fullName}
            onChange={(e) => update("fullName", e.target.value)}
            placeholder="VD: Nguyễn Văn A"
            className="mt-1.5 h-10 w-full rounded-xl border border-white/10 bg-[#041015] px-3 text-xs text-white outline-none focus:border-cyan-500/60"
          />
        </label>

        <label className="block text-xs font-semibold text-slate-300">
          Giới tính {requireGender && <span className="text-rose-400">*</span>}
          <select
            required={requireGender}
            value={value.gender}
            onChange={(e) => update("gender", e.target.value)}
            className="mt-1.5 h-10 w-full rounded-xl border border-white/10 bg-[#041015] px-3 text-xs text-white outline-none focus:border-cyan-500/60"
          >
            <option value="">-- Chọn giới tính --</option>
            <option value="MALE">Nam</option>
            <option value="FEMALE">Nữ</option>
            <option value="OTHER">Khác</option>
          </select>
        </label>

        <label className="block text-xs font-semibold text-slate-300">
          Email {requireEmailOrPhone && !value.phone.trim() && <span className="text-rose-400">*</span>}
          <input
            type="email"
            required={requireEmailOrPhone && !value.phone.trim()}
            value={value.email}
            onChange={(e) => update("email", e.target.value)}
            placeholder="vdv@email.com"
            className="mt-1.5 h-10 w-full rounded-xl border border-white/10 bg-[#041015] px-3 text-xs text-white outline-none focus:border-cyan-500/60"
          />
        </label>

        <label className="block text-xs font-semibold text-slate-300">
          Số điện thoại {requireEmailOrPhone && !value.email.trim() && <span className="text-rose-400">*</span>}
          <input
            type="tel"
            required={requireEmailOrPhone && !value.email.trim()}
            value={value.phone}
            onChange={(e) => update("phone", e.target.value)}
            placeholder="0901234567"
            className="mt-1.5 h-10 w-full rounded-xl border border-white/10 bg-[#041015] px-3 text-xs text-white outline-none focus:border-cyan-500/60"
          />
        </label>

        <label className="block text-xs font-semibold text-slate-300 sm:col-span-2">
          Ngày sinh (tùy chọn)
          <input
            type="date"
            value={value.dateOfBirth}
            onChange={(e) => update("dateOfBirth", e.target.value)}
            className="mt-1.5 h-10 w-full max-w-xs rounded-xl border border-white/10 bg-[#041015] px-3 text-xs text-white outline-none focus:border-cyan-500/60"
          />
        </label>
      </div>

      {profileFields.length > 0 && (
        <div className="border-t border-white/[.06] pt-4">
          <p className="mb-3 text-[11px] font-bold uppercase tracking-wider text-cyan-400">
            Thông tin hồ sơ theo môn thể thao
          </p>
          <DynamicFieldRenderer
            fields={profileFields}
            values={value.profileAttributes}
            onChange={(k, v) =>
              update("profileAttributes", { ...value.profileAttributes, [k]: v })
            }
            idPrefix={`${idPrefix}-profile`}
          />
        </div>
      )}
    </div>
  );
}
