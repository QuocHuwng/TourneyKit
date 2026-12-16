import { Trophy } from "lucide-react";

interface LogoProps {
  compact?: boolean;
}

export function Logo({ compact = false }: LogoProps) {
  return (
    <div className="flex items-center gap-2.5">
      <span className="relative flex size-8 items-center justify-center overflow-hidden rounded-[10px] bg-cyan-600 text-white shadow-[0_0_24px_rgba(37,99,235,.38)]">
        <Trophy className="size-[18px]" />
      </span>
      {!compact && (
        <span className="text-[17px] font-extrabold tracking-[-.04em] text-white">
          Tourney<span className="text-cyan-500">Kit</span>
        </span>
      )}
    </div>
  );
}
