import { create } from "zustand";
import { SPORT_VISUAL_MAP } from "@/constants/sports";
import type {
  AuditLogItem,
  DrawHistoryItem,
  MatchItem,
  Player,
  ScheduleConflict,
  SportType,
  StandingRow,
  Team,
  Tournament,
  TournamentFormat,
  TournamentStatus,
  VisibilityMode,
} from "@/types/common";

const INITIAL_TOURNAMENTS: Tournament[] = [
  {
    id: "t-1",
    code: "scl-2026",
    inviteCode: "SCL-2026",
    title: "Saigon Champions League 2026",
    sport: "Bóng đá",
    visual: "football",
    status: "Đang diễn ra",
    visibility: "PUBLIC",
    format: "GROUP_KNOCKOUT",
    dateRange: "12 Thg 6 — 28 Thg 7, 2026",
    venue: "Sân vận động Hoa Lư, TP.HCM",
    courts: ["Sân A · Hoa Lư", "Sân B · Hoa Lư", "Sân C · Phú Thọ"],
    matchDurationMinutes: 90,
    minRestMinutes: 90,
    maxMatchesPerDay: 2,
    timeWindow: "08:00 – 18:00",
    pointsWin: 3,
    pointsDraw: 1,
    pointsLoss: 0,
    tieBreakers: ["Điểm", "Hiệu số", "Bàn thắng", "Đối đầu"],
    teamCount: 8,
    isLocked: true,
    isMine: true,
  },
  {
    id: "t-2",
    code: "hanoi-badminton-2026",
    inviteCode: "HN-BAD-26",
    title: "Hanoi Open Badminton Cup",
    sport: "Cầu lông",
    visual: "badminton",
    status: "Đăng ký",
    visibility: "PUBLIC",
    format: "GROUP_KNOCKOUT",
    dateRange: "03 — 06 Thg 8, 2026",
    venue: "Nhà thi đấu Cầu Giấy, Hà Nội",
    courts: ["Sân 1 · Cầu Giấy", "Sân 2 · Cầu Giấy", "Sân 3 · Cầu Giấy"],
    matchDurationMinutes: 35,
    minRestMinutes: 30,
    maxMatchesPerDay: 3,
    timeWindow: "08:00 – 17:00",
    pointsWin: 2,
    pointsDraw: 0,
    pointsLoss: 0,
    tieBreakers: ["Điểm", "Hiệu số", "Đối đầu"],
    teamCount: 12,
    isLocked: false,
    isMine: true,
  },
  {
    id: "t-3",
    code: "vn-pickleball-masters",
    inviteCode: "PKB-2026",
    title: "Vietnam Pickleball Masters",
    sport: "Pickleball",
    visual: "pickleball",
    status: "Đã bốc thăm",
    visibility: "PUBLIC",
    format: "ROUND_ROBIN",
    dateRange: "15 — 18 Thg 8, 2026",
    venue: "The Global City, TP.HCM",
    courts: ["Court 1", "Court 2", "Court 3"],
    matchDurationMinutes: 30,
    minRestMinutes: 25,
    maxMatchesPerDay: 4,
    timeWindow: "07:30 – 17:30",
    pointsWin: 2,
    pointsDraw: 0,
    pointsLoss: 0,
    tieBreakers: ["Điểm", "Hiệu số", "Đối đầu"],
    teamCount: 8,
    isLocked: false,
    isMine: false,
  },
  {
    id: "t-4",
    code: "esports-summer-2026",
    inviteCode: "ESP-2026",
    title: "Đấu Trường eSports Mùa Hè",
    sport: "eSports",
    visual: "esport",
    status: "Đang diễn ra",
    visibility: "PUBLIC",
    format: "KNOCKOUT",
    dateRange: "01 Thg 7 — 22 Thg 8, 2026",
    venue: "GG Stadium, Đà Nẵng",
    courts: ["Stage A", "Stage B", "Room C"],
    matchDurationMinutes: 45,
    minRestMinutes: 30,
    maxMatchesPerDay: 3,
    timeWindow: "13:00 – 21:00",
    pointsWin: 3,
    pointsDraw: 0,
    pointsLoss: 0,
    tieBreakers: ["Điểm", "Đối đầu"],
    teamCount: 16,
    isLocked: true,
    isMine: false,
  },
  {
    id: "t-5",
    code: "futsal-sv-2026",
    inviteCode: "FUT-2026",
    title: "Futsal Sinh viên Toàn quốc",
    sport: "Bóng đá",
    visual: "football",
    status: "Kết thúc",
    visibility: "PUBLIC",
    format: "GROUP_KNOCKOUT",
    dateRange: "05 — 18 Thg 5, 2026",
    venue: "ĐH Tôn Đức Thắng, TP.HCM",
    courts: ["Sân 1", "Sân 2", "Sân 3"],
    matchDurationMinutes: 50,
    minRestMinutes: 60,
    maxMatchesPerDay: 2,
    timeWindow: "08:00 – 17:00",
    pointsWin: 3,
    pointsDraw: 1,
    pointsLoss: 0,
    tieBreakers: ["Điểm", "Hiệu số", "Bàn thắng", "Đối đầu"],
    teamCount: 8,
    isLocked: true,
    isMine: false,
  },
  {
    id: "t-6",
    code: "internal-tech-cup",
    inviteCode: "TECH-INT",
    title: "Giải Bóng đá Nội bộ Khối Kỹ thuật",
    sport: "Bóng đá",
    visual: "football",
    status: "Đăng ký",
    visibility: "INTERNAL",
    format: "ROUND_ROBIN",
    dateRange: "20 — 27 Thg 8, 2026",
    venue: "Sân cỏ nhân tạo Chảo Lửa",
    courts: ["Sân 1", "Sân 2"],
    matchDurationMinutes: 60,
    minRestMinutes: 45,
    maxMatchesPerDay: 2,
    timeWindow: "17:30 – 21:00",
    pointsWin: 3,
    pointsDraw: 1,
    pointsLoss: 0,
    tieBreakers: ["Điểm", "Hiệu số", "Bàn thắng", "Đối đầu"],
    teamCount: 6,
    isLocked: false,
    isMine: true,
  },
];

const INITIAL_TEAMS: Team[] = [
  {
    id: "tm-1",
    tournamentId: "t-1",
    name: "FC Thunder",
    captainName: "Trần Minh Quân",
    captainEmail: "quan@fcthunder.vn",
    groupName: "Bảng A",
    seed: 1,
    status: "APPROVED",
    players: [
      { id: "p-1", name: "Trần Minh Quân", jerseyNumber: "10", position: "Tiền đạo" },
      { id: "p-2", name: "Lê Hoàng Nam", jerseyNumber: "7", position: "Tiền vệ" },
      { id: "p-3", name: "Phạm Quốc Bảo", jerseyNumber: "1", position: "Thủ môn" },
    ],
  },
  {
    id: "tm-2",
    tournamentId: "t-1",
    name: "Sài Gòn United",
    captainName: "Nguyễn Hữu Thắng",
    captainEmail: "thang@sgu.vn",
    groupName: "Bảng A",
    seed: 2,
    status: "APPROVED",
    players: [
      { id: "p-4", name: "Nguyễn Hữu Thắng", jerseyNumber: "9", position: "Tiền đạo" },
      { id: "p-5", name: "Võ Tuấn Kiệt", jerseyNumber: "4", position: "Hậu vệ" },
    ],
  },
  {
    id: "tm-3",
    tournamentId: "t-1",
    name: "Golden Stars",
    captainName: "Đặng Đức Anh",
    captainEmail: "anh@goldenstars.vn",
    groupName: "Bảng A",
    seed: null,
    status: "APPROVED",
    players: [
      { id: "p-6", name: "Đặng Đức Anh", jerseyNumber: "8", position: "Tiền vệ" },
      { id: "p-7", name: "Bùi Gia Huy", jerseyNumber: "11", position: "Tiền đạo" },
    ],
  },
  {
    id: "tm-4",
    tournamentId: "t-1",
    name: "Red Dragons",
    captainName: "Hoàng Nhật Minh",
    captainEmail: "minh@reddragons.vn",
    groupName: "Bảng A",
    seed: null,
    status: "APPROVED",
    players: [
      { id: "p-8", name: "Hoàng Nhật Minh", jerseyNumber: "6", position: "Tiền vệ" },
      { id: "p-9", name: "Ngô Tấn Tài", jerseyNumber: "5", position: "Hậu vệ" },
    ],
  },
  {
    id: "tm-5",
    tournamentId: "t-1",
    name: "The Warriors",
    captainName: "Lý Trung Kiên",
    captainEmail: "kien@warriors.vn",
    groupName: "Bảng B",
    seed: 3,
    status: "APPROVED",
    players: [{ id: "p-10", name: "Lý Trung Kiên", jerseyNumber: "14", position: "Tiền vệ" }],
  },
  {
    id: "tm-6",
    tournamentId: "t-1",
    name: "Phoenix FC",
    captainName: "Đỗ Thành Đạt",
    captainEmail: "dat@phoenix.vn",
    groupName: "Bảng B",
    seed: 4,
    status: "APPROVED",
    players: [{ id: "p-11", name: "Đỗ Thành Đạt", jerseyNumber: "2", position: "Hậu vệ" }],
  },
  {
    id: "tm-7",
    tournamentId: "t-1",
    name: "Hanoi Bulls",
    captainName: "Trịnh Văn Long",
    captainEmail: "long@hanoibulls.vn",
    groupName: "Bảng B",
    seed: null,
    status: "APPROVED",
    players: [{ id: "p-12", name: "Trịnh Văn Long", jerseyNumber: "19", position: "Tiền đạo" }],
  },
  {
    id: "tm-8",
    tournamentId: "t-1",
    name: "Blue Ocean",
    captainName: "Phan Vĩnh Khang",
    captainEmail: "khang@blueocean.vn",
    groupName: "Bảng B",
    seed: null,
    status: "APPROVED",
    players: [{ id: "p-13", name: "Phan Vĩnh Khang", jerseyNumber: "22", position: "Thủ môn" }],
  },
  {
    id: "tm-9",
    tournamentId: "t-1",
    name: "Cyber Wolves FC",
    captainName: "Huỳnh Gia Bảo",
    captainEmail: "bao@cyberwolves.vn",
    status: "PENDING",
    players: [
      { id: "p-14", name: "Huỳnh Gia Bảo", jerseyNumber: "10", position: "Đội trưởng" },
      { id: "p-15", name: "Trần Thanh Phong", jerseyNumber: "7", position: "Tiền vệ" },
    ],
  },
  {
    id: "tm-10",
    tournamentId: "t-1",
    name: "District 7 Strikers",
    captainName: "Mai Quang Vinh",
    captainEmail: "vinh@d7strikers.vn",
    status: "PENDING",
    players: [
      { id: "p-16", name: "Mai Quang Vinh", jerseyNumber: "9", position: "Tiền đạo" },
    ],
  },
];

const INITIAL_MATCHES: MatchItem[] = [
  {
    id: "m-1",
    code: "T1",
    tournamentId: "t-1",
    stage: "Vòng bảng",
    groupName: "Bảng A",
    teamA: "FC Thunder",
    teamB: "Sài Gòn United",
    scoreA: 2,
    scoreB: 1,
    status: "FINISHED",
    time: "08:00",
    dateLabel: "Thứ Bảy, 19/07",
    courtIndex: 0,
    courtName: "Sân A · Hoa Lư",
    tone: "blue",
  },
  {
    id: "m-2",
    code: "T2",
    tournamentId: "t-1",
    stage: "Vòng bảng",
    groupName: "Bảng B",
    teamA: "Red Dragons",
    teamB: "The Warriors",
    scoreA: 1,
    scoreB: 1,
    status: "LIVE",
    time: "08:00",
    dateLabel: "Thứ Bảy, 19/07",
    courtIndex: 1,
    courtName: "Sân B · Hoa Lư",
    tone: "violet",
  },
  {
    id: "m-3",
    code: "T3",
    tournamentId: "t-1",
    stage: "Vòng bảng",
    groupName: "Bảng A",
    teamA: "Golden Stars",
    teamB: "Hanoi Bulls",
    scoreA: 1,
    scoreB: 1,
    status: "LIVE",
    time: "09:30",
    dateLabel: "Thứ Bảy, 19/07",
    courtIndex: 0,
    courtName: "Sân A · Hoa Lư",
    tone: "amber",
  },
  {
    id: "m-4",
    code: "T4",
    tournamentId: "t-1",
    stage: "Vòng bảng",
    groupName: "Bảng B",
    teamA: "Phoenix FC",
    teamB: "Blue Ocean",
    scoreA: 0,
    scoreB: 2,
    status: "FINISHED",
    time: "09:30",
    dateLabel: "Thứ Bảy, 19/07",
    courtIndex: 2,
    courtName: "Sân C · Phú Thọ",
    tone: "emerald",
  },
  {
    id: "m-5",
    code: "T5",
    tournamentId: "t-1",
    stage: "Vòng bảng",
    groupName: "Bảng A",
    teamA: "FC Thunder",
    teamB: "Red Dragons",
    scoreA: null,
    scoreB: null,
    status: "SCHEDULED",
    time: "11:00",
    dateLabel: "Thứ Bảy, 19/07",
    courtIndex: 1,
    courtName: "Sân B · Hoa Lư",
    tone: "blue",
  },
  {
    id: "m-6",
    code: "T6",
    tournamentId: "t-1",
    stage: "Vòng bảng",
    groupName: "Bảng B",
    teamA: "The Warriors",
    teamB: "Golden Stars",
    scoreA: null,
    scoreB: null,
    status: "SCHEDULED",
    time: "14:00",
    dateLabel: "Thứ Bảy, 19/07",
    courtIndex: 2,
    courtName: "Sân C · Phú Thọ",
    tone: "violet",
  },
];

const INITIAL_CONFLICTS: ScheduleConflict[] = [
  {
    id: "cf-1",
    matchCode: "T7",
    teamName: "FC Thunder",
    reason:
      "Trận T7 cách trận T1 chỉ 60 phút, thấp hơn thời gian nghỉ tối thiểu 90 phút đã cấu hình.",
    suggestions: [
      {
        id: "sg-1",
        title: "Chuyển T7 sang 15:30",
        detail: "Sân B · Hoa Lư (đủ 150 phút nghỉ)",
        targetTime: "15:30",
        targetCourtIndex: 1,
        targetCourtName: "Sân B · Hoa Lư",
      },
      {
        id: "sg-2",
        title: "Đổi thứ tự cặp đấu",
        detail: "Hoán đổi T7 với T9 vào khung 14:00 · Sân A",
        targetTime: "14:00",
        targetCourtIndex: 0,
        targetCourtName: "Sân A · Hoa Lư",
      },
    ],
  },
];

const INITIAL_DRAW_HISTORY: DrawHistoryItem[] = [
  {
    id: "dr-1",
    drawnAt: "10/07/2026 · 20:15",
    seedValue: "TK-20260710-88421",
    drawnBy: "Nguyễn Quốc Hưng",
    note: "Bốc thăm chính thức tách 4 hạt giống (sắp đội theo ID trước khi trộn)",
    groups: [
      {
        groupName: "Bảng A",
        teams: [
          { name: "FC Thunder", seed: 1 },
          { name: "Sài Gòn United", seed: 2 },
          { name: "Golden Stars" },
          { name: "Red Dragons" },
        ],
      },
      {
        groupName: "Bảng B",
        teams: [
          { name: "The Warriors", seed: 3 },
          { name: "Phoenix FC", seed: 4 },
          { name: "Hanoi Bulls" },
          { name: "Blue Ocean" },
        ],
      },
    ],
  },
];

const INITIAL_STANDINGS: StandingRow[] = [
  {
    rank: 1,
    teamName: "FC Thunder",
    groupName: "Bảng A",
    played: 3,
    won: 2,
    drawn: 1,
    lost: 0,
    goalsFor: 7,
    goalsAgainst: 2,
    goalDiff: 5,
    points: 7,
  },
  {
    rank: 2,
    teamName: "Sài Gòn United",
    groupName: "Bảng A",
    played: 3,
    won: 2,
    drawn: 0,
    lost: 1,
    goalsFor: 5,
    goalsAgainst: 3,
    goalDiff: 2,
    points: 6,
  },
  {
    rank: 3,
    teamName: "Golden Stars",
    groupName: "Bảng A",
    played: 3,
    won: 1,
    drawn: 1,
    lost: 1,
    goalsFor: 3,
    goalsAgainst: 3,
    goalDiff: 0,
    points: 4,
  },
  {
    rank: 4,
    teamName: "Red Dragons",
    groupName: "Bảng A",
    played: 3,
    won: 0,
    drawn: 0,
    lost: 3,
    goalsFor: 1,
    goalsAgainst: 8,
    goalDiff: -7,
    points: 0,
  },
  {
    rank: 1,
    teamName: "Blue Ocean",
    groupName: "Bảng B",
    played: 3,
    won: 2,
    drawn: 1,
    lost: 0,
    goalsFor: 6,
    goalsAgainst: 2,
    goalDiff: 4,
    points: 7,
  },
  {
    rank: 2,
    teamName: "The Warriors",
    groupName: "Bảng B",
    played: 3,
    won: 1,
    drawn: 1,
    lost: 1,
    goalsFor: 4,
    goalsAgainst: 4,
    goalDiff: 0,
    points: 4,
  },
  {
    rank: 3,
    teamName: "Phoenix FC",
    groupName: "Bảng B",
    played: 3,
    won: 1,
    drawn: 1,
    lost: 1,
    goalsFor: 4,
    goalsAgainst: 4,
    goalDiff: 0,
    points: 4,
  },
  {
    rank: 4,
    teamName: "Hanoi Bulls",
    groupName: "Bảng B",
    played: 3,
    won: 0,
    drawn: 1,
    lost: 2,
    goalsFor: 2,
    goalsAgainst: 6,
    goalDiff: -4,
    points: 1,
  },
];

const INITIAL_AUDIT_LOGS: AuditLogItem[] = [
  {
    id: "aud-1",
    actor: "Nguyễn Quốc Hưng (BTC)",
    action: "Khóa dữ liệu cấu hình & thể thức giải",
    target: "Saigon Champions League 2026",
    timestamp: "19/07/2026 · 07:45",
    severity: "CRITICAL",
  },
  {
    id: "aud-2",
    actor: "Nguyễn Quốc Hưng (BTC)",
    action: "Cập nhật tỉ số trận T1 (2 - 1)",
    target: "FC Thunder vs Sài Gòn United",
    timestamp: "19/07/2026 · 09:40",
    severity: "WARNING",
  },
  {
    id: "aud-3",
    actor: "Nguyễn Quốc Hưng (BTC)",
    action: "Bốc thăm chia bảng (Seed: TK-20260710-88421)",
    target: "8 đội · Bảng A & Bảng B",
    timestamp: "10/07/2026 · 20:15",
    severity: "INFO",
  },
];

export interface CreateTournamentPayload {
  title: string;
  sport: SportType;
  venue: string;
  dateRange: string;
  visibility: VisibilityMode;
  format: TournamentFormat;
  courtCount: number;
  timeWindow: string;
  matchDurationMinutes: number;
  minRestMinutes: number;
  maxMatchesPerDay: number;
  pointsWin: number;
  pointsDraw: number;
  pointsLoss: number;
}

interface TournamentStore {
  tournaments: Tournament[];
  teams: Team[];
  matches: MatchItem[];
  conflicts: ScheduleConflict[];
  drawHistory: DrawHistoryItem[];
  standings: StandingRow[];
  auditLogs: AuditLogItem[];
  tieBreakSeed: string | null;
  createTournament: (payload: CreateTournamentPayload) => Tournament;
  updateTournamentSettings: (
    tournamentId: string,
    patch: Partial<Pick<Tournament, "venue" | "visibility" | "status" | "isLocked">>
  ) => void;
  addPlayerToTeam: (teamId: string, player: Player) => void;
  approveTeam: (teamId: string) => void;
  rejectTeam: (teamId: string) => void;
  addTeamRegistration: (
    tournamentId: string,
    teamName: string,
    captainName: string,
    captainEmail: string,
    players: Player[]
  ) => void;
  bulkImportTeams: (tournamentId: string, names: string[]) => void;
  updateMatchScore: (
    matchId: string,
    scoreA: number,
    scoreB: number,
    penaltyNote?: string
  ) => void;
  applyConflictSuggestion: (conflictId: string, suggestionId: string) => void;
  resolveStandingTieBreak: (winnerName: string, seedValue: string) => void;
}

export const useTournamentStore = create<TournamentStore>((set) => ({
  tournaments: INITIAL_TOURNAMENTS,
  teams: INITIAL_TEAMS,
  matches: INITIAL_MATCHES,
  conflicts: INITIAL_CONFLICTS,
  drawHistory: INITIAL_DRAW_HISTORY,
  standings: INITIAL_STANDINGS,
  auditLogs: INITIAL_AUDIT_LOGS,
  tieBreakSeed: null,

  createTournament: (payload) => {
    const slug =
      payload.title
        .toLowerCase()
        .normalize("NFD")
        .replace(/[\u0300-\u036f]/g, "")
        .replace(/[^a-z0-9]+/g, "-")
        .replace(/(^-|-$)/g, "")
        .slice(0, 24) || "giai-moi";
    const id = `t-${Date.now()}`;
    const newT: Tournament = {
      id,
      code: `${slug}-2026`,
      inviteCode: `TK-${Math.floor(1000 + Math.random() * 9000)}`,
      title: payload.title,
      sport: payload.sport,
      visual: SPORT_VISUAL_MAP[payload.sport],
      status: "Đăng ký",
      visibility: payload.visibility,
      format: payload.format,
      dateRange: payload.dateRange || "20 — 28 Thg 8, 2026",
      venue: payload.venue || "Sân thi đấu nội bộ",
      courts: Array.from({ length: payload.courtCount }, (_, i) => `Sân ${i + 1}`),
      matchDurationMinutes: payload.matchDurationMinutes,
      minRestMinutes: payload.minRestMinutes,
      maxMatchesPerDay: payload.maxMatchesPerDay,
      timeWindow: payload.timeWindow,
      pointsWin: payload.pointsWin,
      pointsDraw: payload.pointsDraw,
      pointsLoss: payload.pointsLoss,
      tieBreakers: ["Điểm", "Hiệu số", "Bàn thắng", "Đối đầu"],
      teamCount: 0,
      isLocked: false,
      isMine: true,
    };
    set((state) => ({ tournaments: [newT, ...state.tournaments] }));
    return newT;
  },

  approveTeam: (teamId) =>
    set((state) => {
      const target = state.teams.find((t) => t.id === teamId);
      return {
        teams: state.teams.map((t) =>
          t.id === teamId ? { ...t, status: "APPROVED", groupName: "Bảng B" } : t
        ),
        auditLogs: [
          {
            id: `aud-${Date.now()}`,
            actor: "Nguyễn Quốc Hưng (BTC)",
            action: "Duyệt hồ sơ đăng ký đội",
            target: target?.name || teamId,
            timestamp: "Vừa xong",
            severity: "INFO",
          },
          ...state.auditLogs,
        ],
      };
    }),

  updateTournamentSettings: (tournamentId, patch) =>
    set((state) => {
      const target = state.tournaments.find((t) => t.id === tournamentId);
      return {
        tournaments: state.tournaments.map((t) =>
          t.id === tournamentId ? { ...t, ...patch } : t
        ),
        auditLogs: [
          {
            id: `aud-${Date.now()}`,
            actor: "Nguyễn Quốc Hưng (BTC)",
            action:
              patch.isLocked !== undefined
                ? patch.isLocked
                  ? "Khóa cấu hình & bốc thăm giải"
                  : "Mở khóa cấu hình giải"
                : "Cập nhật thông tin & trạng thái giải",
            target: target?.title || tournamentId,
            timestamp: "Vừa xong",
            severity: patch.isLocked !== undefined ? "CRITICAL" : "WARNING",
          },
          ...state.auditLogs,
        ],
      };
    }),

  addPlayerToTeam: (teamId, player) =>
    set((state) => ({
      teams: state.teams.map((t) =>
        t.id === teamId ? { ...t, players: [...t.players, player] } : t
      ),
    })),

  rejectTeam: (teamId) =>
    set((state) => ({
      teams: state.teams.map((t) => (t.id === teamId ? { ...t, status: "REJECTED" } : t)),
    })),

  addTeamRegistration: (tournamentId, teamName, captainName, captainEmail, players) =>
    set((state) => ({
      teams: [
        {
          id: `tm-${Date.now()}`,
          tournamentId,
          name: teamName,
          captainName,
          captainEmail,
          status: "PENDING",
          players,
        },
        ...state.teams,
      ],
    })),

  bulkImportTeams: (tournamentId, names) =>
    set((state) => ({
      teams: [
        ...names.map((name, idx) => ({
          id: `tm-ai-${Date.now()}-${idx}`,
          tournamentId,
          name,
          captainName: `Đội trưởng ${name}`,
          captainEmail: `captain${idx + 1}@tourneykit.vn`,
          status: "APPROVED" as const,
          groupName: (idx % 2 === 0 ? "Bảng A" : "Bảng B") as "Bảng A" | "Bảng B",
          players: [{ id: `p-ai-${Date.now()}-${idx}`, name: `Đội trưởng ${name}`, jerseyNumber: "10" }],
        })),
        ...state.teams,
      ],
    })),

  updateMatchScore: (matchId, scoreA, scoreB, penaltyNote) =>
    set((state) => ({
      matches: state.matches.map((m) =>
        m.id === matchId
          ? { ...m, scoreA, scoreB, penaltyNote, status: "FINISHED" }
          : m
      ),
    })),

  applyConflictSuggestion: (conflictId, suggestionId) =>
    set((state) => {
      const conflict = state.conflicts.find((c) => c.id === conflictId);
      const suggestion = conflict?.suggestions.find((s) => s.id === suggestionId);
      if (!conflict || !suggestion) return state;

      const resolvedMatch: MatchItem = {
        id: `m-resolved-${Date.now()}`,
        code: conflict.matchCode,
        tournamentId: "t-1",
        stage: "Vòng bảng",
        groupName: "Bảng A",
        teamA: conflict.teamName,
        teamB: "Golden Stars",
        scoreA: null,
        scoreB: null,
        status: "SCHEDULED",
        time: suggestion.targetTime === "15:30" ? "14:00" : suggestion.targetTime,
        dateLabel: "Thứ Bảy, 19/07",
        courtIndex: suggestion.targetCourtIndex,
        courtName: suggestion.targetCourtName,
        tone: "emerald",
      };

      return {
        conflicts: state.conflicts.filter((c) => c.id !== conflictId),
        matches: [...state.matches, resolvedMatch],
      };
    }),

  resolveStandingTieBreak: (winnerName, seedValue) =>
    set((state) => {
      const updated = state.standings.map((row) => {
        if (row.groupName === "Bảng B" && (row.teamName === "The Warriors" || row.teamName === "Phoenix FC")) {
          const isWinner = row.teamName === winnerName;
          return {
            ...row,
            rank: isWinner ? 2 : 3,
            tieBreakWon: isWinner,
          };
        }
        return row;
      });
      updated.sort((a, b) => (a.groupName === b.groupName ? a.rank - b.rank : a.groupName.localeCompare(b.groupName)));
      return {
        standings: updated,
        tieBreakSeed: seedValue,
      };
    }),
}));
