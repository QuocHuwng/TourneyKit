import { axiosClient } from "@/api/axiosClient";

interface ApiEnvelope<T> {
  success: boolean;
  code: string;
  message: string;
  data: T;
}

export interface VenueSummaryDto {
  id: number;
  name: string;
  locationNote: string | null;
  active: boolean;
}

export interface ScheduledMatchDto {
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
  status: string;
  bye: boolean;
}

export interface ScheduleConflictDto {
  matchId: number | null;
  matchCode: string;
  teamAId: number | null;
  teamAName: string;
  teamBId: number | null;
  teamBName: string;
  reasonCode: string;
  detail: string;
}

export interface AutoSchedulePayload {
  eventId?: number | null;
  startDate?: string | null;
  endDate?: string | null;
  overwriteScheduled?: boolean;
}

export interface AutoScheduleResponse {
  tournamentId: number;
  eventId: number | null;
  fullyScheduled: boolean;
  totalTargetMatches: number;
  scheduledCount: number;
  unscheduledCount: number;
  preservedCompletedCount: number;
  elapsedMs: number;
  matches: ScheduledMatchDto[];
  conflicts: ScheduleConflictDto[];
}

export interface TournamentScheduleResponse {
  tournamentId: number;
  eventId: number | null;
  filterDate: string | null;
  venues: VenueSummaryDto[];
  dates: string[];
  timeWindowStart: string;
  timeWindowEnd: string;
  matchDurationMinutes: number;
  minRestMinutes: number;
  maxMatchesPerDay: number;
  totalMatches: number;
  scheduledCount: number;
  unscheduledCount: number;
  completedCount: number;
  scheduledMatches: ScheduledMatchDto[];
  unscheduledMatches: ScheduledMatchDto[];
}

export interface ManualSchedulePayload {
  venueId: number;
  scheduledDate: string;
  scheduledStartTime: string;
  scheduledEndTime?: string | null;
}

export async function getTournamentScheduleApi(
  tournamentId: string | number,
  params?: { date?: string | null; eventId?: number | null }
): Promise<TournamentScheduleResponse> {
  const query: Record<string, string | number> = {};
  if (params?.date) query.date = params.date;
  if (params?.eventId) query.eventId = params.eventId;
  const { data } = await axiosClient.get<ApiEnvelope<TournamentScheduleResponse>>(
    `/tournaments/${tournamentId}/schedule`,
    { params: query }
  );
  return data.data;
}

export async function autoScheduleApi(
  tournamentId: string | number,
  payload: AutoSchedulePayload
): Promise<AutoScheduleResponse> {
  const { data } = await axiosClient.post<ApiEnvelope<AutoScheduleResponse>>(
    `/tournaments/${tournamentId}/schedule/auto`,
    payload
  );
  return data.data;
}

export async function manualUpdateScheduleApi(
  tournamentId: string | number,
  matchId: number,
  payload: ManualSchedulePayload
): Promise<ScheduledMatchDto> {
  const { data } = await axiosClient.patch<ApiEnvelope<ScheduledMatchDto>>(
    `/tournaments/${tournamentId}/matches/${matchId}/schedule`,
    payload
  );
  return data.data;
}
