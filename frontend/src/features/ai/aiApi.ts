import { axiosClient } from "@/api/axiosClient";

interface ApiEnvelope<T> {
  success: boolean;
  code: string;
  message: string;
  data: T;
}

export interface AiChatPayload {
  question: string;
  eventId?: number | null;
}

export interface AiChatResponse {
  answer: string;
  roleScope: "PUBLIC_SPECTATOR" | "ORGANIZER" | string;
  providerMode: "GEMINI_LIVE" | "OFFLINE_FALLBACK" | string;
  cacheHit: boolean;
  promptTokens: number;
  completionTokens: number;
  dataSources: string[];
}

export interface ConflictInputItem {
  matchId: number | null;
  matchCode: string;
  reasonCode: string;
  detail: string;
}

export interface ConflictSuggestionDto {
  matchId: number;
  matchCode: string;
  venueId: number;
  venueName: string;
  scheduledDate: string;
  scheduledStartTime: string;
  scheduledEndTime: string;
  title: string;
  reason: string;
}

export interface ExplainConflictsResponse {
  tournamentId: number;
  eventId: number | null;
  conflictCount: number;
  explanation: string;
  providerMode: "GEMINI_LIVE" | "OFFLINE_FALLBACK" | "NO_CONFLICTS" | string;
  cacheHit: boolean;
  promptTokens: number;
  completionTokens: number;
  verifiedSuggestions: ConflictSuggestionDto[];
}

export async function chatPublicAiApi(
  tournamentCode: string,
  payload: AiChatPayload
): Promise<AiChatResponse> {
  const { data } = await axiosClient.post<ApiEnvelope<AiChatResponse>>(
    `/public/tournaments/${encodeURIComponent(tournamentCode)}/ai/chat`,
    payload
  );
  return data.data;
}

export async function chatOrganizerAiApi(
  tournamentId: string | number,
  payload: AiChatPayload
): Promise<AiChatResponse> {
  const { data } = await axiosClient.post<ApiEnvelope<AiChatResponse>>(
    `/tournaments/${tournamentId}/ai/chat`,
    payload
  );
  return data.data;
}

export async function explainScheduleConflictsApi(
  tournamentId: string | number,
  payload: { eventId?: number | null; conflicts?: ConflictInputItem[] }
): Promise<ExplainConflictsResponse> {
  const { data } = await axiosClient.post<ApiEnvelope<ExplainConflictsResponse>>(
    `/tournaments/${tournamentId}/ai/explain-conflicts`,
    payload
  );
  return data.data;
}
