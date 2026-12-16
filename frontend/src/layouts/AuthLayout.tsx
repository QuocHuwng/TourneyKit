import { Link, Outlet } from "react-router-dom";
import { ArrowLeft } from "lucide-react";
import { Logo } from "@/components/ui/Logo";

export function AuthLayout() {
  return (
    <div className="no-scrollbar relative flex h-screen flex-col items-center justify-center overflow-y-auto bg-[#041015] px-4 py-5 text-slate-100">
      <div className="pointer-events-none fixed inset-0 bg-[radial-gradient(circle_at_70%_10%,rgba(6,182,212,.14),transparent_42%),radial-gradient(circle_at_20%_90%,rgba(20,184,166,.12),transparent_40%)]" />
      <div className="relative my-auto w-full max-w-md">
        <div className="mb-4 flex items-center justify-between">
          <Link to="/">
            <Logo />
          </Link>
          <Link
            to="/"
            className="inline-flex items-center gap-1.5 text-xs font-semibold text-slate-400 hover:text-white"
          >
            <ArrowLeft className="size-3.5" /> Về trang chủ
          </Link>
        </div>
        <div className="rounded-2xl border border-white/[.08] bg-[#08171e]/95 p-6 shadow-2xl backdrop-blur-xl">
          <Outlet />
        </div>
      </div>
    </div>
  );
}
