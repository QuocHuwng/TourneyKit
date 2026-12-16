import { axiosClient } from "@/api/axiosClient";

interface ApiEnvelope<T> {
  success: boolean;
  code: string;
  message: string;
  data: T;
}

export type DrawFormat = "ROUND_ROBIN" | "KNOCKOUT" | "GROUP_KNOCKOUT";

export interface DrawTeamDto {
  teamId: number;
  teamName: string;
  seedNumber: number | null;
  groupId: number | null;
  groupName: string | null;
}

export interface DrawGroupDto {
  groupId: number | null;
  groupName: string;
  displayOrder: number;
  teams: DrawTeamDto[];
}

export interface DrawRevealStepDto {
  stepOrder: number;
  groupName: string;
  slotNumber: number;
  teamId: number;
  teamName: string;
  seedNumber: number | null;
}

export interface StageDto {
  id: number;
  tournamentId: number;
  eventId: number | null;
  name: string;
  stageType: string;
  stageOrder: number;
}

export interface BackendMatchDto {
  id: number;
  tournamentId: number;
  eventId: number | null;
  stageId: number;
  stageType: string | null;
  groupId: number | null;
  groupName: string | null;
  matchCode: string;
  roundNumber: number;
  matchOrder: number;
  teamAId: number | null;
  teamAName: string | null;
  teamBId: number | null;
  teamBName: string | null;
  venueId: number | null;
  scheduledDate: string | null;
  scheduledStartTime: string | null;
  scheduledEndTime: string | null;
  status: string;
  nextMatchId: number | null;
  nextMatchSlot: string | null;
  bye: boolean;
}

export interface ExecuteDrawPayload {
  eventId?: number | null;
  drawFormat: DrawFormat;
  groupCount?: number;
  qualifiersPerGroup?: number;
  randomSeed?: string;
  teamSeeds?: Record<number, number>;
  note?: string;
}

export interface ExecuteDrawResponse {
  drawHistoryId: number;
  tournamentId: number;
  eventId: number | null;
  drawFormat: DrawFormat;
  randomSeed: string;
  algorithmVersion: string;
  reDraw: boolean;
  groups: DrawGroupDto[];
  revealSteps: DrawRevealStepDto[];
  stages: StageDto[];
  matches: BackendMatchDto[];
  drawnAt: string;
}

export interface DrawHistoryItem {
  id: number;
  tournamentId: number;
  eventId: number | null;
  drawType: string;
  randomSeed: string;
  inputSnapshot: Record<string, unknown>;
  resultSnapshot: Record<string, unknown>;
  drawnBy: number | null;
  drawnAt: string;
  note: string | null;
}

export async function getDrawCandidatesApi(
  tournamentId: string | number,
  eventId?: number | null
): Promise<DrawTeamDto[]> {
  const { data } = await axiosClient.get<ApiEnvelope<DrawTeamDto[]>>(
    `/tournaments/${tournamentId}/draw/candidates`,
    { params: eventId ? { eventId } : undefined }
  );
  return data.data;
}

export async function executeDrawApi(
  tournamentId: string | number,
  payload: ExecuteDrawPayload
): Promise<ExecuteDrawResponse> {
  const { data } = await axiosClient.post<ApiEnvelope<ExecuteDrawResponse>>(
    `/tournaments/${tournamentId}/draw`,
    payload
  );
  return data.data;
}

export async function getDrawHistoryApi(
  tournamentId: string | number,
  eventId?: number | null
): Promise<DrawHistoryItem[]> {
  const { data } = await axiosClient.get<ApiEnvelope<DrawHistoryItem[]>>(
    `/tournaments/${tournamentId}/draw/history`,
    { params: eventId ? { eventId } : undefined }
  );
  return data.data;
}

export async function listTournamentMatchesApi(
  tournamentId: string | number,
  params?: { eventId?: number | null; stageId?: number | null }
): Promise<BackendMatchDto[]> {
  const query: Record<string, number> = {};
  if (params?.eventId) query.eventId = params.eventId;
  if (params?.stageId) query.stageId = params.stageId;
  const { data } = await axiosClient.get<ApiEnvelope<BackendMatchDto[]>>(
    `/tournaments/${tournamentId}/matches`,
    { params: query }
  );
  return data.data;
}
