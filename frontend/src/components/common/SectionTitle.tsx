interface SectionTitleProps {
  eyebrow: string;
  title: string;
  description?: string;
}

export function SectionTitle({ eyebrow, title, description }: SectionTitleProps) {
  return (
    <div className="mb-5">
      <p className="mb-1.5 text-[10px] font-bold uppercase tracking-[.15em] text-cyan-400">
        {eyebrow}
      </p>
      <h2 className="text-xl font-extrabold text-white">{title}</h2>
      {description && <p className="mt-1 text-xs text-slate-400">{description}</p>}
    </div>
  );
}
