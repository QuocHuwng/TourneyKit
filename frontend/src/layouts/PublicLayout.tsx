import { Link, NavLink, Outlet, useNavigate } from "react-router-dom";
import { LogOut, Plus, Shield, UserPlus } from "lucide-react";
import { Logo } from "@/components/ui/Logo";
import { useAuthStore } from "@/stores/authStore";

export function PublicLayout() {
  const { user, isAuthenticated, logout } = useAuthStore();
  const navigate = useNavigate();

  return (
    <div className="min-h-screen bg-[#041015] text-slate-100">
      <header className="sticky top-0 z-30 border-b border-white/[.06] bg-[#041015]/90 backdrop-blur-xl">
        <div className="mx-auto flex h-16 max-w-[1460px] items-center justify-between gap-4 px-5 md:grid md:grid-cols-[1fr_auto_1fr] lg:px-10">
          <Link to="/" className="shrink-0 justify-self-start">
            <Logo />
          </Link>
          <nav className="hidden items-center gap-7 justify-self-center whitespace-nowrap text-sm font-semibold md:flex">
            <NavLink
              to="/"
              end
              className={({ isActive }) =>
                isActive
                  ? "text-white transition"
                  : "text-slate-400 transition hover:text-white"
              }
            >
              Khám phá giải đấu
            </NavLink>
            <NavLink
              to="/my-tournaments"
              className={({ isActive }) =>
                isActive
                  ? "text-white transition"
                  : "text-slate-400 transition hover:text-white"
              }
            >
              Giải của tôi
            </NavLink>
            <NavLink
              to="/my-registrations"
              className={({ isActive }) =>
                isActive
                  ? "text-white transition"
                  : "text-slate-400 transition hover:text-white"
              }
            >
              Hồ sơ đăng ký
            </NavLink>
            <NavLink
              to="/my-teams"
              className={({ isActive }) =>
                isActive
                  ? "text-white transition"
                  : "text-slate-400 transition hover:text-white"
              }
            >
              Đội của tôi
            </NavLink>
            <NavLink
              to="/join/NEW"
              className={({ isActive }) =>
                isActive
                  ? "text-white transition"
                  : "text-slate-400 transition hover:text-white"
              }
            >
              <span className="inline-flex items-center gap-1.5">
                <UserPlus className="size-3.5 text-cyan-400" /> Đăng ký đội (Mã mời)
              </span>
            </NavLink>
            {user?.systemRole === "ADMIN" && (
              <NavLink
                to="/admin"
                className={({ isActive }) =>
                  isActive
                    ? "text-amber-300 transition"
                    : "text-amber-400/80 transition hover:text-amber-300"
                }
              >
                <span className="inline-flex items-center gap-1.5">
                  <Shield className="size-3.5" /> Quản trị
                </span>
              </NavLink>
            )}
          </nav>
          <div className="flex shrink-0 items-center justify-self-end gap-2.5">
            {isAuthenticated && user ? (
              <>
                <Link
                  to="/my-tournaments"
                  title={user.fullName}
                  className="hidden items-center gap-2 rounded-lg border border-white/[.08] bg-white/[.03] px-3 py-1.5 text-xs font-semibold text-slate-300 hover:border-cyan-500/40 sm:flex"
                >
                  <span className="flex size-6 shrink-0 items-center justify-center rounded-full bg-gradient-to-br from-cyan-400 to-teal-500 text-[10px] font-extrabold text-slate-950">
                    {user.initials}
                  </span>
                  <span className="max-w-[130px] truncate">{user.fullName}</span>
                </Link>
                <button
                  onClick={() => {
                    logout();
                    navigate("/login");
                  }}
                  title="Đăng xuất"
                  className="shrink-0 rounded-lg border border-white/[.08] p-2 text-slate-400 hover:text-white"
                >
                  <LogOut className="size-4" />
                </button>
              </>
            ) : (
              <Link
                to="/login"
                className="hidden shrink-0 text-sm font-semibold text-slate-300 hover:text-white sm:block"
              >
                Đăng nhập
              </Link>
            )}
            <Link
              to="/tournaments/new"
              className="inline-flex shrink-0 items-center gap-1.5 whitespace-nowrap rounded-lg bg-cyan-600 px-4 py-2.5 text-sm font-bold text-white shadow-[0_8px_24px_rgba(37,99,235,.25)] transition hover:bg-cyan-500"
            >
              <Plus className="size-4" /> Tạo giải đấu
            </Link>
          </div>
        </div>
      </header>
      <Outlet />
    </div>
  );
}
