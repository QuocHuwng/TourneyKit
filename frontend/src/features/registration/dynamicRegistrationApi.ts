import { axiosClient } from "@/api/axiosClient";
import type {
  DynamicRegistrationEntry,
  ParticipantRole,
  TournamentFieldConfig,
} from "@/features/registration/registrationConfigApi";
import type { GenderRule, ParticipationType } from "@/features/sport/sportApi";

interface ApiEnvelope<T> {
  success: boolean;
  code: string;
  message: string;
  data: T;
}

export type RegistrationStatus =
  | "PENDING"
  | "PARTIAL_REVIEWED"
  | "PARTIAL_APPROVED"
  | "APPROVED"
  | "REJECTED"
  | "WITHDRAWN";

export interface PublicEventOption {
  id: number;
  eventCode: string;
  name: string;
  participationType: ParticipationType;
  genderRule: GenderRule;
  minParticipants: number;
  maxParticipants: number;
  maxEntries: number | null;
  activeEntriesCount: number;
  remainingSlots: number | null;
}

export interface PublicRegistrationSchema {
  tournamentId: number;
  code: string;
  inviteCode: string;
  title: string;
  status: string;
  registrationOpen: boolean;
  sportId: number | null;
  sportCode: string | null;
  sportName: string;
  usesJerseyNumber: boolean;
  jerseyMin: number | null;
  jerseyMax: number | null;
  allowMultiEventRegistration: boolean;
  maxEventsPerAthlete: number;
  events: PublicEventOption[];
  fields: TournamentFieldConfig[];
}

export interface ContactInputPayload {
  name: string;
  email: string;
  phone?: string;
}

export interface AthleteInputPayload {
  fullName: string;
  email?: string;
  phone?: string;
  gender?: string;
  dateOfBirth?: string;
  profileAttributes?: Record<string, unknown>;
}

export interface TeamInputPayload {
  name: string;
  attributes?: Record<string, unknown>;
}

export interface MemberInputPayload {
  fullName: string;
  email?: string;
  phone?: string;
  gender?: string;
  dateOfBirth?: string;
  role?: ParticipantRole;
  jerseyNumber?: number | null;
  profileAttributes?: Record<string, unknown>;
  participantAttributes?: Record<string, unknown>;
}

export interface EntrySubmissionPayload {
  eventId: number;
  team?: TeamInputPayload;
  partner?: AthleteInputPayload;
  members?: MemberInputPayload[];
  participantAttributes?: Record<string, unknown>;
  partnerParticipantAttributes?: Record<string, unknown>;
  entryAttributes?: Record<string, unknown>;
}

export interface SubmitRegistrationPayload {
  idempotencyKey?: string;
  contact: ContactInputPayload;
  primaryAthlete?: AthleteInputPayload;
  entries: EntrySubmissionPayload[];
}

export interface RegistrationDetail {
  id: number;
  tournamentId: number;
  submittedByUserId: number | null;
  contactName: string;
  contactEmail: string;
  contactPhone: string | null;
  status: RegistrationStatus;
  idempotencyKey: string | null;
  createdAt: string;
  updatedAt: string;
  entries: DynamicRegistrationEntry[];
}

export async function getPublicRegistrationSchemaApi(
  inviteCode: string
): Promise<PublicRegistrationSchema> {
  const { data } = await axiosClient.get<ApiEnvelope<PublicRegistrationSchema>>(
    `/public/tournaments/${encodeURIComponent(inviteCode.trim())}/registration-schema`
  );
  return data.data;
}

export async function submitDynamicRegistrationApi(
  inviteCode: string,
  payload: SubmitRegistrationPayload
): Promise<RegistrationDetail> {
  const { data } = await axiosClient.post<ApiEnvelope<RegistrationDetail>>(
    `/tournaments/invite/${encodeURIComponent(inviteCode.trim())}/registrations`,
    payload
  );
  return data.data;
}

export async function getMyRegistrationsApi(): Promise<RegistrationDetail[]> {
  const { data } = await axiosClient.get<ApiEnvelope<RegistrationDetail[]>>("/registrations/mine");
  return data.data;
}

export async function withdrawMyEntryApi(
  registrationId: number,
  entryId: number
): Promise<DynamicRegistrationEntry> {
  const { data } = await axiosClient.post<ApiEnvelope<DynamicRegistrationEntry>>(
    `/registrations/${registrationId}/entries/${entryId}/withdraw`
  );
  return data.data;
}
