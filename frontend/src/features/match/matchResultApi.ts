import { axiosClient } from "@/api/axiosClient";

interface ApiEnvelope<T> {
  success: boolean;
  code: string;
  message: string;
  data: T;
}

export interface SetScoreDto {
  setNumber: number;
  scoreA: number;
  scoreB: number;
}

export interface MatchResultPayload {
  scoreA: number;
  scoreB: number;
  penaltyScoreA?: number | null;
  penaltyScoreB?: number | null;
  setScores?: SetScoreDto[] | null;
  outcomeType?: string | null;
  winnerTeamId?: number | null;
  note?: string | null;
}

export interface MatchResultResponse {
  resultId: number | null;
  matchId: number;
  matchCode: string;
  tournamentId: number;
  eventId: number | null;
  stageId: number;
  stageType: string | null;
  matchStatus: string;
  resultStatus: "PENDING" | "DRAFT" | "CONFIRMED" | string;
  teamAId: number | null;
  teamAName: string;
  teamBId: number | null;
  teamBName: string;
  scoreA: number | null;
  scoreB: number | null;
  penaltyScoreA: number | null;
  penaltyScoreB: number | null;
  setScores: SetScoreDto[];
  winnerTeamId: number | null;
  winnerTeamName: string | null;
  outcomeType: string | null;
  note: string | null;
  recordedBy: number | null;
  recordedAt: string | null;
  confirmedBy: number | null;
  confirmedAt: string | null;
  advancedToMatchId: number | null;
  advancedToMatchCode: string | null;
  advancedSlot: string | null;
}

export interface MatchWithResultDto {
  matchId: number;
  matchCode: string;
  eventId: number | null;
  eventName: string | null;
  stageId: number;
  stageType: string | null;
  stageName: string | null;
  groupId: number | null;
  groupName: string | null;
  roundNumber: number;
  matchOrder: number;
  teamAId: number | null;
  teamAName: string;
  teamBId: number | null;
  teamBName: string;
  venueId: number | null;
  venueName: string | null;
  scheduledDate: string | null;
  scheduledStartTime: string | null;
  scheduledEndTime: string | null;
  matchStatus: string;
  bye: boolean;
  nextMatchId: number | null;
  nextMatchSlot: string | null;
  resultStatus: "PENDING" | "DRAFT" | "CONFIRMED" | string;
  scoreA: number | null;
  scoreB: number | null;
  penaltyScoreA: number | null;
  penaltyScoreB: number | null;
  setScores: SetScoreDto[];
  winnerTeamId: number | null;
  winnerTeamName: string | null;
  outcomeType: string | null;
  note: string | null;
  confirmedAt: string | null;
}

export async function listMatchesWithResultsApi(
  tournamentId: string | number,
  eventId?: number | null
): Promise<MatchWithResultDto[]> {
  const { data } = await axiosClient.get<ApiEnvelope<MatchWithResultDto[]>>(
    `/tournaments/${tournamentId}/results`,
    { params: eventId ? { eventId } : undefined }
  );
  return data.data;
}

export async function getMatchResultApi(
  tournamentId: string | number,
  matchId: number
): Promise<MatchResultResponse> {
  const { data } = await axiosClient.get<ApiEnvelope<MatchResultResponse>>(
    `/tournaments/${tournamentId}/matches/${matchId}/result`
  );
  return data.data;
}

export async function submitMatchResultApi(
  tournamentId: string | number,
  matchId: number,
  payload: MatchResultPayload
): Promise<MatchResultResponse> {
  const { data } = await axiosClient.post<ApiEnvelope<MatchResultResponse>>(
    `/tournaments/${tournamentId}/matches/${matchId}/result`,
    payload
  );
  return data.data;
}

export async function updateDraftMatchResultApi(
  tournamentId: string | number,
  matchId: number,
  payload: MatchResultPayload
): Promise<MatchResultResponse> {
  const { data } = await axiosClient.put<ApiEnvelope<MatchResultResponse>>(
    `/tournaments/${tournamentId}/matches/${matchId}/result`,
    payload
  );
  return data.data;
}

export async function confirmMatchResultApi(
  tournamentId: string | number,
  matchId: number
): Promise<MatchResultResponse> {
  const { data } = await axiosClient.post<ApiEnvelope<MatchResultResponse>>(
    `/tournaments/${tournamentId}/matches/${matchId}/result/confirm`
  );
  return data.data;
}
