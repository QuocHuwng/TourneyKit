import { Plus, Trash2, Users } from "lucide-react";
import { DynamicFieldRenderer } from "@/features/registration/components/DynamicFieldRenderer";
import type { PublicEventOption } from "@/features/registration/dynamicRegistrationApi";
import type {
  ParticipantRole,
  TournamentFieldConfig,
} from "@/features/registration/registrationConfigApi";

export interface TeamMemberFormState {
  id: string;
  fullName: string;
  email: string;
  phone: string;
  gender: string;
  role: ParticipantRole;
  jerseyNumber: string;
  profileAttributes: Record<string, unknown>;
  participantAttributes: Record<string, unknown>;
}

export interface TeamEntryFormState {
  teamName: string;
  teamAttributes: Record<string, unknown>;
  members: TeamMemberFormState[];
}

interface TeamRosterSectionProps {
  event: PublicEventOption;
  value: TeamEntryFormState;
  onChange: (next: TeamEntryFormState) => void;
  teamFields: TournamentFieldConfig[];
  profileFields: TournamentFieldConfig[];
  participantFields: TournamentFieldConfig[];
  usesJerseyNumber: boolean;
  jerseyMin: number | null;
  jerseyMax: number | null;
  allowAnonymousMembers: boolean;
}

export function createEmptyMember(index: number): TeamMemberFormState {
  return {
    id: `m-${Date.now()}-${Math.random().toString(36).slice(2, 7)}`,
    fullName: "",
    email: "",
    phone: "",
    gender: "",
    role: index === 0 ? "CAPTAIN" : "PLAYER",
    jerseyNumber: "",
    profileAttributes: {},
    participantAttributes: {},
  };
}

export function TeamRosterSection({
  event,
  value,
  onChange,
  teamFields,
  profileFields,
  participantFields,
  usesJerseyNumber,
  jerseyMin,
  jerseyMax,
  allowAnonymousMembers,
}: TeamRosterSectionProps) {
  const requireGender = event.genderRule !== "ANY";

  const addMember = () => {
    if (value.members.length >= event.maxParticipants) return;
    onChange({
      ...value,
      members: [...value.members, createEmptyMember(value.members.length)],
    });
  };

  const removeMember = (id: string) => {
    if (value.members.length <= event.minParticipants) return;
    onChange({
      ...value,
      members: value.members.filter((m) => m.id !== id),
    });
  };

  const updateMember = (id: string, patch: Partial<TeamMemberFormState>) => {
    onChange({
      ...value,
      members: value.members.map((m) => (m.id === id ? { ...m, ...patch } : m)),
    });
  };

  return (
    <div className="space-y-5">
      {/* Team Info + TEAM scope dynamic fields */}
      <div className="space-y-4 rounded-xl border border-white/[.08] bg-[#041015] p-4">
        <label className="block text-xs font-semibold text-slate-300">
          Tên đội / CLB <span className="text-rose-400">*</span>
          <input
            required
            value={value.teamName}
            onChange={(e) => onChange({ ...value, teamName: e.target.value })}
            placeholder="VD: FC Ánh Sáng"
            className="mt-1.5 h-10 w-full rounded-xl border border-white/10 bg-[#091a21] px-3 text-xs text-white outline-none focus:border-cyan-500/60"
          />
        </label>

        {teamFields.length > 0 && (
          <DynamicFieldRenderer
            fields={teamFields}
            values={value.teamAttributes}
            onChange={(k, v) =>
              onChange({
                ...value,
                teamAttributes: { ...value.teamAttributes, [k]: v },
              })
            }
            idPrefix={`team-${event.id}`}
          />
        )}
      </div>

      {/* Team Members Roster */}
      <div className="space-y-3">
        <div className="flex flex-wrap items-center justify-between gap-2">
          <div>
            <span className="flex items-center gap-2 text-xs font-bold text-white">
              <Users className="size-4 text-cyan-400" />
              Danh sách thành viên ({value.members.length} / {event.minParticipants}–{event.maxParticipants} người)
            </span>
            {allowAnonymousMembers && (
              <p className="mt-0.5 text-[11px] text-slate-400">
                Email / SĐT của thành viên là tùy chọn (hệ thống tự định danh ẩn danh nếu chưa có).
              </p>
            )}
          </div>
          <button
            type="button"
            disabled={value.members.length >= event.maxParticipants}
            onClick={addMember}
            className="inline-flex items-center gap-1 rounded-lg border border-cyan-500/30 bg-cyan-500/10 px-3 py-1.5 text-xs font-bold text-cyan-300 hover:bg-cyan-500/20 disabled:opacity-40"
          >
            <Plus className="size-3.5" /> Thêm thành viên
          </button>
        </div>

        <div className="space-y-3">
          {value.members.map((member, idx) => (
            <div
              key={member.id}
              className="space-y-3 rounded-xl border border-white/[.08] bg-[#041015] p-4"
            >
              <div className="flex items-center justify-between">
                <span className="text-xs font-bold text-cyan-300">
                  Thành viên #{idx + 1} {idx === 0 ? "(Đội trưởng)" : ""}
                </span>
                <button
                  type="button"
                  disabled={value.members.length <= event.minParticipants}
                  onClick={() => removeMember(member.id)}
                  className="rounded-lg border border-white/10 p-1.5 text-slate-400 hover:border-rose-400/40 hover:text-rose-300 disabled:opacity-30"
                >
                  <Trash2 className="size-3.5" />
                </button>
              </div>

              <div className="grid gap-3 sm:grid-cols-2 lg:grid-cols-4">
                <label className="block text-xs font-semibold text-slate-300">
                  Họ tên <span className="text-rose-400">*</span>
                  <input
                    required
                    value={member.fullName}
                    onChange={(e) => updateMember(member.id, { fullName: e.target.value })}
                    placeholder={`Thành viên #${idx + 1}`}
                    className="mt-1 h-9 w-full rounded-lg border border-white/10 bg-[#091a21] px-2.5 text-xs text-white outline-none"
                  />
                </label>

                <label className="block text-xs font-semibold text-slate-300">
                  Vai trò
                  <select
                    value={member.role}
                    onChange={(e) =>
                      updateMember(member.id, { role: e.target.value as ParticipantRole })
                    }
                    className="mt-1 h-9 w-full rounded-lg border border-white/10 bg-[#091a21] px-2.5 text-xs text-white outline-none"
                  >
                    <option value="CAPTAIN">Đội trưởng</option>
                    <option value="PLAYER">Thi đấu chính</option>
                    <option value="SUBSTITUTE">Dự bị</option>
                  </select>
                </label>

                {usesJerseyNumber && (
                  <label className="block text-xs font-semibold text-slate-300">
                    Số áo ({jerseyMin}–{jerseyMax}) <span className="text-rose-400">*</span>
                    <input
                      type="number"
                      required
                      min={jerseyMin ?? 0}
                      max={jerseyMax ?? 99}
                      value={member.jerseyNumber}
                      onChange={(e) => updateMember(member.id, { jerseyNumber: e.target.value })}
                      placeholder={`${jerseyMin ?? 1}-${jerseyMax ?? 99}`}
                      className="mt-1 h-9 w-full rounded-lg border border-white/10 bg-[#091a21] px-2.5 text-xs text-white outline-none"
                    />
                  </label>
                )}

                <label className="block text-xs font-semibold text-slate-300">
                  Giới tính {requireGender && <span className="text-rose-400">*</span>}
                  <select
                    required={requireGender}
                    value={member.gender}
                    onChange={(e) => updateMember(member.id, { gender: e.target.value })}
                    className="mt-1 h-9 w-full rounded-lg border border-white/10 bg-[#091a21] px-2.5 text-xs text-white outline-none"
                  >
                    <option value="">-- Chọn --</option>
                    <option value="MALE">Nam</option>
                    <option value="FEMALE">Nữ</option>
                    <option value="OTHER">Khác</option>
                  </select>
                </label>

                <label className="block text-xs font-semibold text-slate-300">
                  Email {!allowAnonymousMembers && !member.phone.trim() && <span className="text-rose-400">*</span>}
                  <input
                    type="email"
                    required={!allowAnonymousMembers && !member.phone.trim()}
                    value={member.email}
                    onChange={(e) => updateMember(member.id, { email: e.target.value })}
                    placeholder="Tùy chọn"
                    className="mt-1 h-9 w-full rounded-lg border border-white/10 bg-[#091a21] px-2.5 text-xs text-white outline-none"
                  />
                </label>

                <label className="block text-xs font-semibold text-slate-300">
                  Số điện thoại {!allowAnonymousMembers && !member.email.trim() && <span className="text-rose-400">*</span>}
                  <input
                    type="tel"
                    required={!allowAnonymousMembers && !member.email.trim()}
                    value={member.phone}
                    onChange={(e) => updateMember(member.id, { phone: e.target.value })}
                    placeholder="Tùy chọn"
                    className="mt-1 h-9 w-full rounded-lg border border-white/10 bg-[#091a21] px-2.5 text-xs text-white outline-none"
                  />
                </label>
              </div>

              {participantFields.length > 0 && (
                <DynamicFieldRenderer
                  fields={participantFields}
                  values={member.participantAttributes}
                  onChange={(k, v) =>
                    updateMember(member.id, {
                      participantAttributes: { ...member.participantAttributes, [k]: v },
                    })
                  }
                  idPrefix={`m-part-${event.id}-${member.id}`}
                  excludeKeys={usesJerseyNumber ? ["jersey_number"] : []}
                  compact
                />
              )}

              {profileFields.length > 0 && (
                <DynamicFieldRenderer
                  fields={profileFields}
                  values={member.profileAttributes}
                  onChange={(k, v) =>
                    updateMember(member.id, {
                      profileAttributes: { ...member.profileAttributes, [k]: v },
                    })
                  }
                  idPrefix={`m-prof-${event.id}-${member.id}`}
                  compact
                />
              )}
            </div>
          ))}
        </div>
      </div>
    </div>
  );
}
