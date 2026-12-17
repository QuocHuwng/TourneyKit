import type {
  PublicStatusFilter,
  SportType,
  TournamentFormat,
  TournamentStatus,
  VisualType,
} from "@/types/common";

export const SPORT_OPTIONS: SportType[] = [
  "Bóng đá",
  "Cầu lông",
  "Pickleball",
  "Bóng chuyền",
  "Bóng rổ",
  "Bóng bàn",
  "Cờ vua",
  "eSports",
  "Khác",
];

export const SPORT_VISUAL_MAP: Record<SportType, VisualType> = {
  "Bóng đá": "football",
  "Cầu lông": "badminton",
  Pickleball: "pickleball",
  "Bóng chuyền": "volleyball",
  eSports: "esport",
  "Bóng rổ": "basketball",
  "Bóng bàn": "tabletennis",
  "Cờ vua": "chess",
  Khác: "other",
};

export const SPORT_IMAGE_MAP: Partial<Record<VisualType, string>> = {
  football: "/images/sports/football.jpg",
  badminton: "/images/sports/badminton.jpg",
  pickleball: "/images/sports/pickleball.png",
  volleyball: "/images/sports/volleyball.jpg",
  basketball: "/images/sports/basketball.jpg",
  tabletennis: "/images/sports/tabletennis.jpg",
  chess: "/images/sports/chess.jpg",
};

export const SPORT_MARKS: Record<SportType, string> = {
  "Bóng đá": "⚽",
  "Cầu lông": "◒",
  Pickleball: "●",
  "Bóng chuyền": "🏐",
  eSports: "⌁",
  "Bóng rổ": "◉",
  "Bóng bàn": "◎",
  "Cờ vua": "♔",
  Khác: "★",
};

export const FORMAT_LABELS: Record<TournamentFormat, string> = {
  ROUND_ROBIN: "Vòng tròn tính điểm",
  KNOCKOUT: "Loại trực tiếp (Knock-out)",
  GROUP_KNOCKOUT: "Chia bảng + Knock-out",
};

export const TOURNAMENT_STEPS: TournamentStatus[] = [
  "Nháp",
  "Đăng ký",
  "Đã bốc thăm",
  "Đang diễn ra",
  "Kết thúc",
];

export function mapToPublicStatus(
  status: TournamentStatus
): Exclude<PublicStatusFilter, "Tất cả trạng thái"> | null {
  if (status === "Nháp") return null;
  if (status === "Đăng ký" || status === "Đã bốc thăm") return "Sắp diễn ra";
  return status;
}
