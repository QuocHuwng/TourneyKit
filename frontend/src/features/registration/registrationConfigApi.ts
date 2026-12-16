import { axiosClient } from "@/api/axiosClient";
import type {
  FieldDataType,
  FieldScope,
  GenderRule,
  ParticipationType,
  UniqueScope,
} from "@/features/sport/sportApi";

interface ApiEnvelope<T> {
  success: boolean;
  code: string;
  message: string;
  data: T;
}

export type RegistrationEntryStatus = "PENDING" | "APPROVED" | "REJECTED" | "WITHDRAWN";
export type AthleteIdentityType = "EMAIL" | "PHONE" | "USER" | "ANONYMOUS";
export type ParticipantRole = "PLAYER" | "CAPTAIN" | "PARTNER" | "SUBSTITUTE";

export interface TournamentEventConfig {
  id: number;
  tournamentId: number;
  eventCode: string;
  name: string;
  participationType: ParticipationType;
  genderRule: GenderRule;
  minParticipants: number;
  maxParticipants: number;
  maxEntries: number | null;
  displayOrder: number;
  active: boolean;
}

export interface TournamentFieldConfig {
  id: number;
  tournamentId: number;
  sourceTemplateId: number | null;
  scope: FieldScope;
  fieldKey: string;
  label: string;
  dataType: FieldDataType;
  required: boolean;
  enabled: boolean;
  systemLocked: boolean;
  uniqueScope: UniqueScope;
  options: string[];
  validationRules: Record<string, unknown>;
  displayOrder: number;
  archived: boolean;
}

export interface TournamentRegistrationConfig {
  tournamentId: number;
  sportId: number | null;
  sportCode: string | null;
  sportName: string;
  usesJerseyNumber: boolean;
  jerseyMin: number | null;
  jerseyMax: number | null;
  supportedParticipationTypes: ParticipationType[];
  allowMultiEventRegistration: boolean;
  maxEventsPerAthlete: number;
  hasExistingRegistrations: boolean;
  events: TournamentEventConfig[];
  fields: TournamentFieldConfig[];
}

export interface CloneSummaryResponse {
  clonedEvents: number;
  skippedEvents: number;
  clonedFields: number;
  skippedFields: number;
}

export interface UpdateTournamentSportConfigPayload {
  sportId: number;
  allowMultiEventRegistration?: boolean;
  maxEventsPerAthlete?: number;
  autoCloneDefaults?: boolean;
}

export interface UpsertTournamentEventPayload {
  eventCode: string;
  name: string;
  participationType: ParticipationType;
  genderRule?: GenderRule;
  minParticipants?: number;
  maxParticipants?: number;
  maxEntries?: number | null;
  displayOrder?: number;
  active?: boolean;
}

export interface CreateTournamentFieldPayload {
  scope: FieldScope;
  fieldKey: string;
  label: string;
  dataType: FieldDataType;
  required: boolean;
  enabled?: boolean;
  uniqueScope?: UniqueScope;
  options?: string[];
  validationRules?: Record<string, unknown>;
  displayOrder?: number;
}

export interface UpdateTournamentFieldPayload {
  scope?: FieldScope;
  label: string;
  dataType?: FieldDataType;
  required?: boolean;
  enabled?: boolean;
  uniqueScope?: UniqueScope;
  options?: string[];
  validationRules?: Record<string, unknown>;
  displayOrder?: number;
}

export interface DynamicParticipant {
  id: number;
  athleteId: number;
  fullName: string | null;
  identityType: AthleteIdentityType | null;
  gender: string | null;
  dateOfBirth: string | null;
  role: ParticipantRole;
  jerseyNumber: number | null;
  participantAttributes: Record<string, unknown>;
  athleteSnapshot: Record<string, unknown>;
  snapshotLockedAt: string | null;
  active: boolean;
}

export interface DynamicRegistrationEntry {
  id: number;
  registrationId: number;
  tournamentId: number;
  eventId: number;
  eventCode: string | null;
  eventName: string | null;
  participationType: ParticipationType | null;
  teamId: number | null;
  entryName: string;
  status: RegistrationEntryStatus;
  entryAttributes: Record<string, unknown>;
  reviewNote: string | null;
  reviewedBy: number | null;
  reviewedAt: string | null;
  createdAt: string;
  participants: DynamicParticipant[];
}

export async function getTournamentRegistrationConfigApi(
  tournamentId: string | number
): Promise<TournamentRegistrationConfig> {
  const { data } = await axiosClient.get<ApiEnvelope<TournamentRegistrationConfig>>(
    `/tournaments/${tournamentId}/registration-config`
  );
  return data.data;
}

export async function updateTournamentSportConfigApi(
  tournamentId: string | number,
  payload: UpdateTournamentSportConfigPayload
): Promise<TournamentRegistrationConfig> {
  const { data } = await axiosClient.put<ApiEnvelope<TournamentRegistrationConfig>>(
    `/tournaments/${tournamentId}/registration-config/sport`,
    payload
  );
  return data.data;
}

export async function triggerAutoCloneApi(
  tournamentId: string | number,
  eventId?: number
): Promise<CloneSummaryResponse> {
  const { data } = await axiosClient.post<ApiEnvelope<CloneSummaryResponse>>(
    `/tournaments/${tournamentId}/registration-config/auto-clone`,
    null,
    { params: eventId ? { eventId } : undefined }
  );
  return data.data;
}

export async function createTournamentEventApi(
  tournamentId: string | number,
  payload: UpsertTournamentEventPayload
): Promise<TournamentEventConfig> {
  const { data } = await axiosClient.post<ApiEnvelope<TournamentEventConfig>>(
    `/tournaments/${tournamentId}/registration-config/events`,
    payload
  );
  return data.data;
}

export async function updateTournamentEventApi(
  tournamentId: string | number,
  eventId: number,
  payload: UpsertTournamentEventPayload
): Promise<TournamentEventConfig> {
  const { data } = await axiosClient.put<ApiEnvelope<TournamentEventConfig>>(
    `/tournaments/${tournamentId}/registration-config/events/${eventId}`,
    payload
  );
  return data.data;
}

export async function createTournamentFieldApi(
  tournamentId: string | number,
  payload: CreateTournamentFieldPayload
): Promise<TournamentFieldConfig> {
  const { data } = await axiosClient.post<ApiEnvelope<TournamentFieldConfig>>(
    `/tournaments/${tournamentId}/registration-config/fields`,
    payload
  );
  return data.data;
}

export async function updateTournamentFieldApi(
  tournamentId: string | number,
  fieldId: number,
  payload: UpdateTournamentFieldPayload
): Promise<TournamentFieldConfig> {
  const { data } = await axiosClient.put<ApiEnvelope<TournamentFieldConfig>>(
    `/tournaments/${tournamentId}/registration-config/fields/${fieldId}`,
    payload
  );
  return data.data;
}

export async function toggleTournamentFieldApi(
  tournamentId: string | number,
  fieldId: number,
  enabled: boolean
): Promise<TournamentFieldConfig> {
  const { data } = await axiosClient.patch<ApiEnvelope<TournamentFieldConfig>>(
    `/tournaments/${tournamentId}/registration-config/fields/${fieldId}/toggle`,
    { enabled }
  );
  return data.data;
}

export async function reorderTournamentFieldsApi(
  tournamentId: string | number,
  items: { fieldId: number; displayOrder: number }[]
): Promise<TournamentFieldConfig[]> {
  const { data } = await axiosClient.patch<ApiEnvelope<TournamentFieldConfig[]>>(
    `/tournaments/${tournamentId}/registration-config/fields/reorder`,
    { items }
  );
  return data.data;
}

export async function deleteOrArchiveTournamentFieldApi(
  tournamentId: string | number,
  fieldId: number
): Promise<void> {
  await axiosClient.delete(`/tournaments/${tournamentId}/registration-config/fields/${fieldId}`);
}

export async function listOrganizerRegistrationEntriesApi(
  tournamentId: string | number,
  params?: { eventId?: number; status?: RegistrationEntryStatus }
): Promise<DynamicRegistrationEntry[]> {
  const { data } = await axiosClient.get<ApiEnvelope<DynamicRegistrationEntry[]>>(
    `/tournaments/${tournamentId}/registrations`,
    { params }
  );
  return data.data;
}

export async function reviewRegistrationEntryApi(
  tournamentId: string | number,
  entryId: number,
  payload: { targetStatus: RegistrationEntryStatus; reviewNote?: string }
): Promise<DynamicRegistrationEntry> {
  const { data } = await axiosClient.patch<ApiEnvelope<DynamicRegistrationEntry>>(
    `/tournaments/${tournamentId}/registration-entries/${entryId}/review`,
    payload
  );
  return data.data;
}
