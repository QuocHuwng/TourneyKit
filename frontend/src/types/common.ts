export type SportType =
  | "Bóng đá"
  | "Cầu lông"
  | "Pickleball"
  | "Bóng chuyền"
  | "eSports"
  | "Bóng rổ"
  | "Bóng bàn"
  | "Cờ vua"
  | "Khác";

export type VisualType =
  | "football"
  | "badminton"
  | "pickleball"
  | "volleyball"
  | "esport"
  | "basketball"
  | "tabletennis"
  | "chess"
  | "other";

export type TournamentStatus =
  | "Nháp"
  | "Đăng ký"
  | "Đã bốc thăm"
  | "Đang diễn ra"
  | "Kết thúc";

export type PublicStatusFilter =
  | "Tất cả trạng thái"
  | "Sắp diễn ra"
  | "Đang diễn ra"
  | "Kết thúc";

export type VisibilityMode = "PUBLIC" | "INTERNAL";

export type TournamentFormat =
  | "ROUND_ROBIN"
  | "KNOCKOUT"
  | "GROUP_KNOCKOUT";

export type TournamentRole = "ORGANIZER" | "CAPTAIN" | "SPECTATOR";

export interface UserProfile {
  id: string;
  fullName: string;
  email: string;
  initials: string;
  avatarUrl?: string | null;
  role: TournamentRole;
  systemRole: "USER" | "ADMIN";
}

export interface Player {
  id: string;
  name: string;
  jerseyNumber?: string;
  position?: string;
}

export interface Team {
  id: string;
  tournamentId: string;
  name: string;
  captainName: string;
  captainEmail: string;
  groupName?: "Bảng A" | "Bảng B";
  seed?: number | null;
  status: "APPROVED" | "PENDING" | "REJECTED";
  players: Player[];
}

export interface MatchItem {
  id: string;
  code: string;
  tournamentId: string;
  stage: "Vòng bảng" | "Tứ kết" | "Bán kết" | "Chung kết";
  groupName?: "Bảng A" | "Bảng B";
  teamA: string;
  teamB: string;
  scoreA: number | null;
  scoreB: number | null;
  penaltyNote?: string;
  status: "SCHEDULED" | "LIVE" | "FINISHED" | "WALKOVER";
  time: string;
  dateLabel: string;
  courtIndex: number;
  courtName: string;
  tone: "blue" | "violet" | "amber" | "emerald";
}

export interface DrawHistoryItem {
  id: string;
  drawnAt: string;
  seedValue: string;
  drawnBy: string;
  note: string;
  groups: {
    groupName: "Bảng A" | "Bảng B";
    teams: { name: string; seed?: number | null }[];
  }[];
}

export interface StandingRow {
  rank: number;
  teamName: string;
  groupName: "Bảng A" | "Bảng B";
  played: number;
  won: number;
  drawn: number;
  lost: number;
  goalsFor: number;
  goalsAgainst: number;
  goalDiff: number;
  points: number;
  tieBreakWon?: boolean;
}

export interface ScheduleConflict {
  id: string;
  matchCode: string;
  teamName: string;
  reason: string;
  suggestions: {
    id: string;
    title: string;
    detail: string;
    targetTime: string;
    targetCourtIndex: number;
    targetCourtName: string;
  }[];
}

export interface Tournament {
  id: string;
  code: string;
  inviteCode: string;
  title: string;
  sport: SportType;
  visual: VisualType;
  status: TournamentStatus;
  visibility: VisibilityMode;
  format: TournamentFormat;
  dateRange: string;
  venue: string;
  courts: string[];
  matchDurationMinutes: number;
  minRestMinutes: number;
  maxMatchesPerDay: number;
  timeWindow: string;
  pointsWin: number;
  pointsDraw: number;
  pointsLoss: number;
  tieBreakers: string[];
  teamCount: number;
  isLocked: boolean;
  isMine?: boolean;
}

export interface AuditLogItem {
  id: string;
  actor: string;
  action: string;
  target: string;
  timestamp: string;
  severity: "INFO" | "WARNING" | "CRITICAL";
}

export interface AiChatMessage {
  id: string;
  sender: "ai" | "user";
  text: string;
  highlightCard?: {
    timeLabel: string;
    venueLabel: string;
  };
  footerNote?: string;
}
