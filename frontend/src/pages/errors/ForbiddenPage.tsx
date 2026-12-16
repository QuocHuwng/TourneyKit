import { Link } from "react-router-dom";
import { ArrowLeft, LogIn, ShieldAlert } from "lucide-react";
import { useAuthStore } from "@/stores/authStore";

export function ForbiddenPage() {
  const { user } = useAuthStore();

  const currentRoleLabel =
    user?.role === "CAPTAIN"
      ? "Đội trưởng"
      : user?.role === "ORGANIZER"
        ? "Ban tổ chức"
        : "Khán giả";

  return (
    <div className="flex min-h-screen flex-col items-center justify-center bg-[#041015] px-5 text-center text-slate-100">
      <div className="max-w-md rounded-2xl border border-rose-400/25 bg-[#08171e] p-8 shadow-2xl">
        <span className="mx-auto flex size-14 items-center justify-center rounded-2xl bg-rose-500/15 text-rose-400">
          <ShieldAlert className="size-7" />
        </span>
        <p className="mt-4 text-xs font-extrabold uppercase tracking-[.2em] text-rose-400">
          Lỗi 403 · Không có quyền truy cập
        </p>
        <h1 className="mt-2 text-2xl font-extrabold text-white">
          Khu vực dành riêng cho Ban tổ chức
        </h1>
        <p className="mt-3 text-xs leading-5 text-slate-400">
          Tài khoản hiện tại của bạn đang ở vai trò <b className="text-white">{currentRoleLabel}</b>, không có quyền chỉnh sửa cấu hình, duyệt đội hoặc xếp lịch trong Workspace giải đấu này.
        </p>

        <div className="mt-6 flex flex-col gap-2.5 sm:flex-row sm:justify-center">
          <Link
            to="/"
            className="inline-flex items-center justify-center gap-1.5 rounded-xl border border-white/10 px-4 py-2.5 text-xs font-bold text-slate-200 hover:border-cyan-400/40"
          >
            <ArrowLeft className="size-3.5" /> Về trang chủ
          </Link>
          <Link
            to="/login"
            className="inline-flex items-center justify-center gap-1.5 rounded-xl bg-cyan-600 px-4 py-2.5 text-xs font-bold text-white hover:bg-cyan-500"
          >
            <LogIn className="size-3.5" /> Đăng nhập tài khoản khác
          </Link>
        </div>
      </div>
    </div>
  );
}
