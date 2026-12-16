import { axiosClient } from "@/api/axiosClient";

interface ApiEnvelope<T> {
  success: boolean;
  code: string;
  message: string;
  data: T;
}

export interface BackendPlayer {
  id: number;
  fullName: string;
  jerseyNumber: string | null;
  position: string | null;
  captain: boolean;
}

export interface BackendTeam {
  id: number;
  tournamentId: number;
  name: string;
  captainName: string;
  captainEmail: string;
  registrationStatus: "PENDING" | "APPROVED" | "REJECTED";
  seedNumber: number | null;
  groupId: number | null;
  players: BackendPlayer[];
}

export async function getMyTeamsApi(): Promise<BackendTeam[]> {
  const { data } = await axiosClient.get<ApiEnvelope<BackendTeam[]>>("/teams/mine");
  return data.data;
}

export async function getOrganizerTeamsApi(
  tournamentId: string | number
): Promise<BackendTeam[]> {
  const { data } = await axiosClient.get<ApiEnvelope<BackendTeam[]>>(
    `/tournaments/${tournamentId}/teams`
  );
  return data.data;
}

export async function approveTeamApi(
  tournamentId: string | number,
  teamId: number
): Promise<BackendTeam> {
  const { data } = await axiosClient.post<ApiEnvelope<BackendTeam>>(
    `/tournaments/${tournamentId}/teams/${teamId}/approve`
  );
  return data.data;
}

export async function rejectTeamApi(
  tournamentId: string | number,
  teamId: number
): Promise<BackendTeam> {
  const { data } = await axiosClient.post<ApiEnvelope<BackendTeam>>(
    `/tournaments/${tournamentId}/teams/${teamId}/reject`
  );
  return data.data;
}

export async function registerTeamByInviteApi(
  inviteCode: string,
  payload: {
    teamName: string;
    captainName: string;
    captainEmail: string;
    players: {
      fullName: string;
      jerseyNumber?: string;
      position?: string;
      captain?: boolean;
    }[];
  }
): Promise<BackendTeam> {
  const { data } = await axiosClient.post<ApiEnvelope<BackendTeam>>(
    `/registrations/invite/${encodeURIComponent(inviteCode)}`,
    payload
  );
  return data.data;
}

export async function addPlayerToTeamApi(
  teamId: number,
  player: { fullName: string; jerseyNumber?: string; position?: string; captain?: boolean }
): Promise<BackendTeam> {
  const { data } = await axiosClient.post<ApiEnvelope<BackendTeam>>(
    `/teams/${teamId}/players`,
    player
  );
  return data.data;
}
