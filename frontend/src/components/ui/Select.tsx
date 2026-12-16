import { ChevronDown } from "lucide-react";

interface SelectProps {
  value: string;
  onChange: (value: string) => void;
  options: string[];
  className?: string;
}

export function Select({ value, onChange, options, className = "min-w-48" }: SelectProps) {
  return (
    <label className={`relative ${className}`}>
      <select
        value={value}
        onChange={(e) => onChange(e.target.value)}
        className="h-12 w-full appearance-none rounded-xl border border-white/[.07] bg-[#081820] px-4 pr-10 text-sm font-medium text-slate-300 outline-none focus:border-cyan-500/60"
      >
        {options.map((opt) => (
          <option key={opt} value={opt}>
            {opt}
          </option>
        ))}
      </select>
      <ChevronDown className="pointer-events-none absolute right-3.5 top-4 size-4 text-slate-500" />
    </label>
  );
}
