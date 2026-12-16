import type { VisualType } from "@/types/common";

interface SportVisualProps {
  type: VisualType;
  heightClass?: string;
}

const VISUAL_MARKS: Record<VisualType, string> = {
  football: "⚽",
  badminton: "◒",
  pickleball: "●",
  esport: "⌁",
  basketball: "◉",
  tabletennis: "◎",
  chess: "♔",
  other: "★",
};

export function SportVisual({ type, heightClass }: SportVisualProps) {
  const isPhoto = type === "football";
  return (
    <div
      className={`sport-visual ${type} ${heightClass || ""}`}
      style={
        isPhoto
          ? {
              backgroundImage:
                "linear-gradient(180deg, transparent 15%, rgba(5,9,18,.68) 100%), url('/images/sports/stadium-night.png')",
            }
          : undefined
      }
    >
      {!isPhoto && (
        <>
          <span className="visual-ring" />
          <span className="visual-mark">{VISUAL_MARKS[type]}</span>
        </>
      )}
      <div className="absolute inset-x-0 bottom-0 h-px bg-gradient-to-r from-transparent via-white/15 to-transparent" />
    </div>
  );
}
