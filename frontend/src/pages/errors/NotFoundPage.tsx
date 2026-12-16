import { Link } from "react-router-dom";

export function NotFoundPage() {
  return (
    <div className="flex min-h-screen flex-col items-center justify-center bg-[#041015] px-5 text-center text-slate-100">
      <p className="text-xs font-extrabold uppercase tracking-[.2em] text-cyan-400">Lỗi 404</p>
      <h1 className="mt-2 text-3xl font-extrabold text-white">Không tìm thấy trang yêu cầu</h1>
      <p className="mt-2 max-w-md text-sm text-slate-400">
        Đường dẫn giải đấu không tồn tại hoặc đã bị thay đổi.
      </p>
      <Link
        to="/"
        className="mt-6 rounded-xl bg-cyan-600 px-5 py-2.5 text-sm font-bold text-white hover:bg-cyan-500"
      >
        Quay về trang chủ
      </Link>
    </div>
  );
}
