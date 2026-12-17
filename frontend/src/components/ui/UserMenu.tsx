import { useEffect, useRef, useState } from "react";
import { useNavigate } from "react-router-dom";
import { ChevronDown, LogOut, User } from "lucide-react";
import { useAuthStore } from "@/stores/authStore";

interface UserMenuProps {
  compact?: boolean;
}

export function UserMenu({ compact = false }: UserMenuProps) {
  const { user, logout } = useAuthStore();
  const navigate = useNavigate();
  const [open, setOpen] = useState(false);
  const containerRef = useRef<HTMLDivElement | null>(null);

  useEffect(() => {
    if (!open) return;
    const handleOutside = (e: MouseEvent) => {
      if (containerRef.current && !containerRef.current.contains(e.target as Node)) {
        setOpen(false);
      }
    };
    const handleEsc = (e: KeyboardEvent) => {
      if (e.key === "Escape") setOpen(false);
    };
    document.addEventListener("mousedown", handleOutside);
    document.addEventListener("keydown", handleEsc);
    return () => {
      document.removeEventListener("mousedown", handleOutside);
      document.removeEventListener("keydown", handleEsc);
    };
  }, [open]);

  if (!user) return null;

  return (
    <div ref={containerRef} className="relative">
      {compact ? (
        <button
          type="button"
          onClick={() => setOpen((v) => !v)}
          title={user.fullName}
          aria-expanded={open}
          aria-haspopup="menu"
          className="flex size-8 items-center justify-center overflow-hidden rounded-full bg-gradient-to-br from-cyan-400 to-teal-500 text-xs font-extrabold text-slate-950 ring-2 ring-transparent transition hover:ring-cyan-400/60"
        >
          {user.avatarUrl ? (
            <img
              key={user.avatarUrl}
              src={user.avatarUrl}
              alt={user.fullName}
              className="size-full object-cover"
            />
          ) : (
            user.initials
          )}
        </button>
      ) : (
        <button
          type="button"
          onClick={() => setOpen((v) => !v)}
          title={user.fullName}
          aria-expanded={open}
          aria-haspopup="menu"
          className="flex items-center gap-2 rounded-lg border border-white/[.08] bg-white/[.03] px-3 py-1.5 text-xs font-semibold text-slate-200 transition hover:border-cyan-500/45 hover:bg-white/[.06]"
        >
          {user.avatarUrl ? (
            <img
              key={user.avatarUrl}
              src={user.avatarUrl}
              alt={user.fullName}
              className="size-6 shrink-0 rounded-full object-cover"
            />
          ) : (
            <span className="flex size-6 shrink-0 items-center justify-center rounded-full bg-gradient-to-br from-cyan-400 to-teal-500 text-[10px] font-extrabold text-slate-950">
              {user.initials}
            </span>
          )}
          <span className="hidden max-w-[130px] truncate sm:inline">{user.fullName}</span>
          <ChevronDown
            className={`hidden size-3.5 text-slate-400 transition-transform sm:block ${open ? "rotate-180" : ""}`}
          />
        </button>
      )}

      {open && (
        <div
          role="menu"
          className="absolute right-0 z-50 mt-2 w-48 overflow-hidden rounded-xl border border-white/10 bg-[#091a21] p-1.5 shadow-[0_16px_40px_rgba(0,0,0,.55)]"
        >
          <button
            type="button"
            role="menuitem"
            onClick={() => {
              setOpen(false);
              navigate("/profile");
            }}
            className="flex w-full items-center gap-2.5 rounded-lg px-3 py-2.5 text-left text-xs font-semibold text-slate-200 transition hover:bg-white/[.07] hover:text-white"
          >
            <User className="size-4 text-cyan-400" />
            Xem thông tin
          </button>

          <div className="my-1 h-px bg-white/[.07]" />

          <button
            type="button"
            role="menuitem"
            onClick={() => {
              setOpen(false);
              logout();
              navigate("/login", { replace: true });
            }}
            className="flex w-full items-center gap-2.5 rounded-lg px-3 py-2.5 text-left text-xs font-semibold text-rose-300 transition hover:bg-rose-500/15 hover:text-rose-200"
          >
            <LogOut className="size-4 text-rose-400" />
            Đăng xuất
          </button>
        </div>
      )}
    </div>
  );
}
