import { axiosClient } from "@/api/axiosClient";
import type { MatchWithResultDto } from "@/features/match/matchResultApi";
import type { TournamentStandingsResponse } from "@/features/standing/standingsApi";

interface ApiEnvelope<T> {
  success: boolean;
  code: string;
  message: string;
  data: T;
}

export interface PublicEventSummaryDto {
  id: number;
  eventCode: string;
  name: string;
  participationType: string;
}

export interface PublicTeamSummaryDto {
  teamId: number;
  name: string;
  eventId: number | null;
  groupId: number | null;
  groupName: string | null;
  seedNumber: number | null;
}

export async function listPublicTournamentEventsApi(code: string): Promise<PublicEventSummaryDto[]> {
  const { data } = await axiosClient.get<ApiEnvelope<PublicEventSummaryDto[]>>(
    `/public/tournaments/${encodeURIComponent(code)}/events`
  );
  return data.data;
}

export async function listPublicTournamentMatchesApi(
  code: string,
  eventId?: number | null
): Promise<MatchWithResultDto[]> {
  const { data } = await axiosClient.get<ApiEnvelope<MatchWithResultDto[]>>(
    `/public/tournaments/${encodeURIComponent(code)}/matches`,
    { params: eventId ? { eventId } : undefined }
  );
  return data.data;
}

export async function getPublicTournamentStandingsApi(
  code: string,
  params?: { eventId?: number | null; groupId?: number | null }
): Promise<TournamentStandingsResponse> {
  const query: Record<string, number> = {};
  if (params?.eventId) query.eventId = params.eventId;
  if (params?.groupId) query.groupId = params.groupId;
  const { data } = await axiosClient.get<ApiEnvelope<TournamentStandingsResponse>>(
    `/public/tournaments/${encodeURIComponent(code)}/standings`,
    { params: query }
  );
  return data.data;
}

export async function listPublicTournamentTeamsApi(
  code: string,
  eventId?: number | null
): Promise<PublicTeamSummaryDto[]> {
  const { data } = await axiosClient.get<ApiEnvelope<PublicTeamSummaryDto[]>>(
    `/public/tournaments/${encodeURIComponent(code)}/teams`,
    { params: eventId ? { eventId } : undefined }
  );
  return data.data;
}
