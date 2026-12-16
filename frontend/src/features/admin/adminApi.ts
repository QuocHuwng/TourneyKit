import { axiosClient } from "@/api/axiosClient";

interface ApiEnvelope<T> {
  success: boolean;
  code: string;
  message: string;
  data: T;
}

export interface AdminOverview {
  totalUsers: number;
  activeUsers: number;
  totalTournaments: number;
  publicTournaments: number;
  totalAiCalls: number;
  totalAiTokens: number;
  totalAuditLogs: number;
}

export interface AdminUserItem {
  id: number;
  fullName: string;
  email: string;
  systemRole: "USER" | "ADMIN";
  active: boolean;
  emailVerified: boolean;
  createdAt: string;
}

export interface AdminTournamentItem {
  id: number;
  code: string;
  inviteCode: string;
  title: string;
  sport: string;
  visibility: "PUBLIC" | "INTERNAL";
  status: string;
  locked: boolean;
  createdBy: number;
  createdAt: string;
}

export interface AdminAiUsageItem {
  id: number;
  tournamentId: number | null;
  userId: number | null;
  featureType: string;
  promptTokens: number;
  completionTokens: number;
  status: string;
  createdAt: string;
}

export interface AdminAuditLogItem {
  id: number;
  tournamentId: number | null;
  actorName: string;
  action: string;
  targetType: string | null;
  targetId: string | null;
  severity: string;
  createdAt: string;
}

export async function getAdminOverviewApi(): Promise<AdminOverview> {
  const { data } = await axiosClient.get<ApiEnvelope<AdminOverview>>("/admin/overview");
  return data.data;
}

export async function getAdminUsersApi(): Promise<AdminUserItem[]> {
  const { data } = await axiosClient.get<ApiEnvelope<AdminUserItem[]>>("/admin/users");
  return data.data;
}

export async function updateAdminUserStatusApi(
  userId: number,
  active: boolean
): Promise<AdminUserItem> {
  const { data } = await axiosClient.patch<ApiEnvelope<AdminUserItem>>(
    `/admin/users/${userId}/status`,
    { active }
  );
  return data.data;
}

export async function getAdminTournamentsApi(): Promise<AdminTournamentItem[]> {
  const { data } = await axiosClient.get<ApiEnvelope<AdminTournamentItem[]>>(
    "/admin/tournaments"
  );
  return data.data;
}

export async function updateAdminTournamentVisibilityApi(
  tournamentId: number,
  visibility: "PUBLIC" | "INTERNAL"
): Promise<AdminTournamentItem> {
  const { data } = await axiosClient.patch<ApiEnvelope<AdminTournamentItem>>(
    `/admin/tournaments/${tournamentId}/visibility`,
    { visibility }
  );
  return data.data;
}

export async function getAdminAiUsageApi(): Promise<AdminAiUsageItem[]> {
  const { data } = await axiosClient.get<ApiEnvelope<AdminAiUsageItem[]>>("/admin/ai-usage");
  return data.data;
}

export async function getAdminAuditLogsApi(): Promise<AdminAuditLogItem[]> {
  const { data } = await axiosClient.get<ApiEnvelope<AdminAuditLogItem[]>>(
    "/admin/audit-logs"
  );
  return data.data;
}
