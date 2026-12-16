interface StatusPillProps {
  status: string;
}

export function StatusPill({ status }: StatusPillProps) {
  const styles =
    status === "Đang diễn ra"
      ? "bg-emerald-400/12 text-emerald-400 border-emerald-400/20"
      : status === "Sắp diễn ra" || status === "Đăng ký" || status === "Đã bốc thăm"
        ? "bg-cyan-400/12 text-cyan-400 border-cyan-400/20"
        : status === "Nháp"
          ? "bg-amber-400/12 text-amber-300 border-amber-400/20"
          : "bg-slate-400/10 text-slate-400 border-slate-400/15";

  return (
    <span
      className={`inline-flex items-center gap-1.5 rounded-full border px-2.5 py-1 text-[10px] font-bold uppercase tracking-[.08em] ${styles}`}
    >
      {status === "Đang diễn ra" && (
        <span className="live-dot size-1.5 rounded-full bg-emerald-400" />
      )}
      {status}
    </span>
  );
}
