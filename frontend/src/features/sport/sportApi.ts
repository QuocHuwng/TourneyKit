import { axiosClient } from "@/api/axiosClient";

interface ApiEnvelope<T> {
  success: boolean;
  code: string;
  message: string;
  data: T;
}

export type FieldScope = "ATHLETE_PROFILE" | "PARTICIPANT" | "TEAM" | "ENTRY";
export type FieldDataType =
  | "TEXT"
  | "NUMBER"
  | "SELECT"
  | "MULTI_SELECT"
  | "RADIO"
  | "DATE"
  | "BOOLEAN";
export type UniqueScope = "NONE" | "TEAM" | "EVENT" | "TOURNAMENT";
export type ParticipationType = "INDIVIDUAL" | "PAIR" | "TEAM";
export type GenderRule = "ANY" | "MALE_ONLY" | "FEMALE_ONLY" | "MIXED";

export interface SportSummary {
  id: number;
  code: string;
  name: string;
  supportedParticipationTypes: ParticipationType[];
  allowMultiEventDefault: boolean;
  usesJerseyNumber: boolean;
  jerseyMin: number | null;
  jerseyMax: number | null;
  active: boolean;
}

export interface DefaultEventTemplate {
  eventCode: string;
  name: string;
  participationType: ParticipationType;
  genderRule: GenderRule;
  minParticipants: number;
  maxParticipants: number;
}

export interface SportFieldTemplate {
  id: number;
  sportId: number;
  scope: FieldScope;
  fieldKey: string;
  label: string;
  dataType: FieldDataType;
  required: boolean;
  uniqueScope: UniqueScope;
  options: string[];
  validationRules: Record<string, unknown>;
  displayOrder: number;
  active: boolean;
}

export interface SportDetail {
  id: number;
  code: string;
  name: string;
  supportedParticipationTypes: ParticipationType[];
  allowMultiEventDefault: boolean;
  usesJerseyNumber: boolean;
  jerseyMin: number | null;
  jerseyMax: number | null;
  defaultEvents: DefaultEventTemplate[];
  rules: Record<string, unknown>;
  fieldTemplates: SportFieldTemplate[];
  active: boolean;
}

export const PARTICIPATION_TYPE_LABELS: Record<ParticipationType, string> = {
  INDIVIDUAL: "Cá nhân",
  PAIR: "Đôi / Cặp",
  TEAM: "Đội nhóm",
};

export const GENDER_RULE_LABELS: Record<GenderRule, string> = {
  ANY: "Tự do (Mọi giới tính)",
  MALE_ONLY: "Chỉ Nam",
  FEMALE_ONLY: "Chỉ Nữ",
  MIXED: "Nam Nữ phối hợp",
};

export const FIELD_SCOPE_LABELS: Record<FieldScope, string> = {
  ATHLETE_PROFILE: "Hồ sơ VĐV",
  PARTICIPANT: "Tham gia thi đấu",
  TEAM: "Thông tin đội",
  ENTRY: "Thông tin nội dung",
};

export const FIELD_DATA_TYPE_LABELS: Record<FieldDataType, string> = {
  TEXT: "Văn bản (Text)",
  NUMBER: "Số (Number)",
  SELECT: "Danh sách chọn 1 (Select)",
  MULTI_SELECT: "Chọn nhiều (Multi-Select)",
  RADIO: "Nút chọn (Radio)",
  DATE: "Ngày tháng (Date)",
  BOOLEAN: "Đúng / Sai (Boolean)",
};

export const UNIQUE_SCOPE_LABELS: Record<UniqueScope, string> = {
  NONE: "Không ràng buộc",
  TEAM: "Duy nhất trong đội",
  EVENT: "Duy nhất trong nội dung",
  TOURNAMENT: "Duy nhất toàn giải",
};

export async function getPublicSportsApi(): Promise<SportSummary[]> {
  const { data } = await axiosClient.get<ApiEnvelope<SportSummary[]>>("/public/sports");
  return data.data;
}

export async function getPublicSportDetailApi(sportId: number): Promise<SportDetail> {
  const { data } = await axiosClient.get<ApiEnvelope<SportDetail>>(`/public/sports/${sportId}`);
  return data.data;
}
