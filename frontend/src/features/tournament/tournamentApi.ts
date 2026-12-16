import { axiosClient } from "@/api/axiosClient";

interface ApiEnvelope<T> {
  success: boolean;
  code: string;
  message: string;
  data: T;
}

export interface BackendTournament {
  id: number;
  code: string;
  inviteCode: string;
  title: string;
  sport: string;
  sportId?: number | null;
  allowMultiEventRegistration?: boolean;
  maxEventsPerAthlete?: number;
  description: string | null;
  venueAddress: string | null;
  startDate: string | null;
  endDate: string | null;
  visibility: "PUBLIC" | "INTERNAL";
  format: "ROUND_ROBIN" | "KNOCKOUT" | "GROUP_KNOCKOUT";
  status: "DRAFT" | "REGISTRATION" | "DRAWN" | "IN_PROGRESS" | "COMPLETED";
  timeWindowStart: string;
  timeWindowEnd: string;
  matchDurationMinutes: number;
  minRestMinutes: number;
  maxMatchesPerDay: number;
  locked: boolean;
  venues: string[];
}

export interface CreateTournamentApiPayload {
  title: string;
  sport?: string;
  sportId?: number;
  allowMultiEventRegistration?: boolean;
  maxEventsPerAthlete?: number;
  description?: string;
  venueAddress?: string;
  startDate?: string;
  endDate?: string;
  visibility: "PUBLIC" | "INTERNAL";
  format: "ROUND_ROBIN" | "KNOCKOUT" | "GROUP_KNOCKOUT";
  venueNames: string[];
  timeWindowStart: string;
  timeWindowEnd: string;
  matchDurationMinutes: number;
  minRestMinutes: number;
  maxMatchesPerDay: number;
  pointsWin: number;
  pointsDraw: number;
  pointsLoss: number;
}

export function mapBackendStatusLabel(status: BackendTournament["status"]): string {
  switch (status) {
    case "DRAFT":
      return "Nháp";
    case "REGISTRATION":
      return "Đăng ký";
    case "DRAWN":
      return "Đã bốc thăm";
    case "IN_PROGRESS":
      return "Đang diễn ra";
    case "COMPLETED":
      return "Kết thúc";
    default:
      return status;
  }
}

export async function getPublicTournamentsApi(params?: {
  q?: string;
  status?: string;
  sport?: string;
}): Promise<BackendTournament[]> {
  const { data } = await axiosClient.get<ApiEnvelope<BackendTournament[]>>(
    "/public/tournaments",
    { params }
  );
  return data.data;
}

export async function getPublicTournamentByCodeApi(
  code: string
): Promise<BackendTournament> {
  const { data } = await axiosClient.get<ApiEnvelope<BackendTournament>>(
    `/public/tournaments/${encodeURIComponent(code)}`
  );
  return data.data;
}

export async function getOrganizerTournamentApi(
  id: string | number
): Promise<BackendTournament> {
  const { data } = await axiosClient.get<ApiEnvelope<BackendTournament>>(
    `/tournaments/${id}`
  );
  return data.data;
}

export async function updateTournamentSettingsApi(
  id: string | number,
  payload: {
    venueAddress?: string;
    visibility?: "PUBLIC" | "INTERNAL";
    status?: BackendTournament["status"];
    locked?: boolean;
  }
): Promise<BackendTournament> {
  const { data } = await axiosClient.patch<ApiEnvelope<BackendTournament>>(
    `/tournaments/${id}/settings`,
    payload
  );
  return data.data;
}

export interface BackendAuditLog {
  id: number;
  tournamentId: number | null;
  actorName: string;
  action: string;
  targetType: string | null;
  targetId: string | null;
  severity: "INFO" | "WARNING" | "CRITICAL";
  createdAt: string;
}

export async function getTournamentAuditLogsApi(
  id: string | number
): Promise<BackendAuditLog[]> {
  const { data } = await axiosClient.get<ApiEnvelope<BackendAuditLog[]>>(
    `/tournaments/${id}/audit-logs`
  );
  return data.data;
}

export async function getMyTournamentsApi(): Promise<BackendTournament[]> {
  const { data } = await axiosClient.get<ApiEnvelope<BackendTournament[]>>(
    "/tournaments/mine"
  );
  return data.data;
}

export async function createTournamentApi(
  payload: CreateTournamentApiPayload
): Promise<BackendTournament> {
  const { data } = await axiosClient.post<ApiEnvelope<BackendTournament>>(
    "/tournaments",
    payload
  );
  return data.data;
}
