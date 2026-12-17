import { SPORT_IMAGE_MAP } from "@/constants/sports";
import type { VisualType } from "@/types/common";

interface SportVisualProps {
  type: VisualType;
  heightClass?: string;
}

const VISUAL_MARKS: Record<VisualType, string> = {
  football: "⚽",
  badminton: "◒",
  pickleball: "●",
  volleyball: "🏐",
  esport: "⌁",
  basketball: "◉",
  tabletennis: "◎",
  chess: "♔",
  other: "★",
};

const PHOTO_POSITION: Partial<Record<VisualType, string>> = {
  badminton: "50% 28%",
  football: "50% 52%",
  volleyball: "50% 32%",
  basketball: "50% 48%",
  tabletennis: "50% 52%",
  chess: "50% 45%",
  pickleball: "50% 50%",
};

export function SportVisual({ type, heightClass }: SportVisualProps) {
  const imageUrl = SPORT_IMAGE_MAP[type];
  const hasPhoto = Boolean(imageUrl);
  return (
    <div className={`sport-visual ${type} ${hasPhoto ? "has-photo" : ""} ${heightClass || ""}`}>
      {hasPhoto ? (
        <>
          <img
            src={imageUrl}
            alt={type}
            loading="lazy"
            className="h-full w-full object-cover transition-transform duration-500 group-hover:scale-105"
            style={{ objectPosition: PHOTO_POSITION[type] || "50% 50%" }}
          />
          <div className="pointer-events-none absolute inset-0 bg-gradient-to-t from-[#041015]/75 via-[#041015]/10 to-transparent" />
        </>
      ) : (
        <>
          <span className="visual-ring" />
          <span className="visual-mark">{VISUAL_MARKS[type]}</span>
        </>
      )}
      <div className="absolute inset-x-0 bottom-0 h-px bg-gradient-to-r from-transparent via-white/15 to-transparent" />
    </div>
  );
}
