import { axiosClient } from "@/api/axiosClient";

interface ApiEnvelope<T> {
  success: boolean;
  code: string;
  message: string;
  data: T;
}

export interface RankingRuleDto {
  pointsWin: number;
  pointsDraw: number;
  pointsLoss: number;
  tieBreakerOrder: string[];
}

export interface StandingRowDto {
  rank: number;
  teamId: number;
  teamName: string;
  played: number;
  won: number;
  drawn: number;
  lost: number;
  goalsFor: number;
  goalsAgainst: number;
  goalDiff: number;
  points: number;
  tiedWithPrevious: boolean;
}

export interface GroupStandingDto {
  groupId: number | null;
  groupName: string;
  eventId: number | null;
  eventName: string | null;
  rows: StandingRowDto[];
}

export interface TournamentStandingsResponse {
  tournamentId: number;
  eventId: number | null;
  eventName: string | null;
  groupId: number | null;
  rankingRule: RankingRuleDto;
  groups: GroupStandingDto[];
}

export async function getTournamentStandingsApi(
  tournamentId: string | number,
  params?: { eventId?: number | null; groupId?: number | null }
): Promise<TournamentStandingsResponse> {
  const query: Record<string, number> = {};
  if (params?.eventId) query.eventId = params.eventId;
  if (params?.groupId) query.groupId = params.groupId;
  const { data } = await axiosClient.get<ApiEnvelope<TournamentStandingsResponse>>(
    `/tournaments/${tournamentId}/standings`,
    { params: query }
  );
  return data.data;
}
