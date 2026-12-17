import axios from "axios";
import { useState } from "react";
import { Link, useLocation, useNavigate } from "react-router-dom";
import { AlertCircle, CheckCircle2, Eye, EyeOff, Loader2 } from "lucide-react";
import { loginApi } from "@/features/auth/authApi";
import {
  type FieldErrors,
  type LoginFormValues,
  validateLoginForm,
} from "@/features/auth/authValidation";
import { useAuthStore } from "@/stores/authStore";

export function LoginPage() {
  const { setAuthSession } = useAuthStore();
  const navigate = useNavigate();
  const location = useLocation();
  const routeNotice = (location.state as { notice?: string } | null)?.notice ?? null;

  const [values, setValues] = useState<LoginFormValues>({
    email: "",
    password: "",
  });
  const [errors, setErrors] = useState<FieldErrors<LoginFormValues>>({});
  const [touched, setTouched] = useState<Partial<Record<keyof LoginFormValues, boolean>>>({});
  const [showPassword, setShowPassword] = useState(false);
  const [loading, setLoading] = useState(false);
  const [serverError, setServerError] = useState<string | null>(null);
  const [loginSuccess, setLoginSuccess] = useState<string | null>(routeNotice);

  const handleChange = (field: keyof LoginFormValues, value: string) => {
    const next = { ...values, [field]: value };
    setValues(next);
    setServerError(null);
    if (touched[field]) {
      setErrors(validateLoginForm(next));
    }
  };

  const handleBlur = (field: keyof LoginFormValues) => {
    setTouched((prev) => ({ ...prev, [field]: true }));
    setErrors(validateLoginForm(values));
  };

  const handleSubmit = async (e: React.FormEvent) => {
    e.preventDefault();
    setTouched({ email: true, password: true });
    const validationErrors = validateLoginForm(values);
    setErrors(validationErrors);
    if (Object.keys(validationErrors).length > 0) return;

    setLoading(true);
    setServerError(null);
    try {
      const auth = await loginApi({
        email: values.email.trim(),
        password: values.password,
      });
      const sysRole = auth.user.systemRole === "ADMIN" ? "ADMIN" : "USER";
      setAuthSession({
        id: auth.user.id,
        fullName: auth.user.fullName,
        email: auth.user.email,
        accessToken: auth.accessToken,
        avatarUrl: auth.user.avatarUrl ?? null,
        systemRole: sysRole,
      });
      setLoginSuccess(`Đăng nhập thành công! Chào mừng ${auth.user.fullName}.`);
      window.setTimeout(
        () => navigate(sysRole === "ADMIN" ? "/admin" : "/my-tournaments"),
        800
      );
    } catch (err) {
      if (axios.isAxiosError(err)) {
        const msg = (err.response?.data as { message?: string } | undefined)?.message;
        setServerError(
          msg || "Không kết nối được Backend (:8080). Hãy kiểm tra cửa sổ Backend đang chạy."
        );
      } else {
        setServerError("Đăng nhập thất bại. Vui lòng thử lại.");
      }
    } finally {
      setLoading(false);
    }
  };

  return (
    <div>
      <h1 className="text-2xl font-extrabold text-white">Đăng nhập TourneyKit</h1>
      <p className="mt-1.5 text-xs text-slate-400">
        Vai trò (Ban tổ chức / Đội trưởng / Khán giả) được phân quyền tự động theo từng giải đấu.
      </p>

      {serverError && (
        <div className="mt-4 flex items-start gap-2 rounded-xl border border-rose-500/35 bg-rose-500/10 p-3 text-xs text-rose-200">
          <AlertCircle className="mt-0.5 size-4 shrink-0 text-rose-400" />
          <span>{serverError}</span>
        </div>
      )}

      {loginSuccess && (
        <div className="mt-4 flex items-start gap-2 rounded-xl border border-emerald-400/35 bg-emerald-500/15 p-3 text-xs text-emerald-200">
          <CheckCircle2 className="mt-0.5 size-4 shrink-0 text-emerald-400" />
          <span>{loginSuccess}</span>
        </div>
      )}

      <form onSubmit={handleSubmit} noValidate className="mt-6 space-y-4">
        <div>
          <label className="block text-xs font-semibold text-slate-300" htmlFor="login-email">
            Email *
          </label>
          <input
            id="login-email"
            type="email"
            autoComplete="email"
            value={values.email}
            onChange={(e) => handleChange("email", e.target.value)}
            onBlur={() => handleBlur("email")}
            placeholder="btc@tourneykit.vn"
            aria-invalid={Boolean(touched.email && errors.email)}
            className={`mt-1.5 h-11 w-full rounded-xl border bg-[#041015] px-4 text-sm text-white outline-none transition placeholder:text-slate-600 ${
              touched.email && errors.email
                ? "border-rose-500/70 focus:border-rose-400"
                : "border-white/10 focus:border-cyan-500/60"
            }`}
          />
          {touched.email && errors.email && (
            <p className="mt-1.5 flex items-center gap-1.5 text-[11px] font-medium text-rose-400">
              <AlertCircle className="size-3.5 shrink-0" /> {errors.email}
            </p>
          )}
        </div>

        <div>
          <div className="flex items-center justify-between">
            <label className="block text-xs font-semibold text-slate-300" htmlFor="login-password">
              Mật khẩu *
            </label>
            <Link
              to="/forgot-password"
              className="text-[11px] font-semibold text-cyan-400 hover:underline"
            >
              Quên mật khẩu?
            </Link>
          </div>
          <div className="relative mt-1.5">
            <input
              id="login-password"
              type={showPassword ? "text" : "password"}
              autoComplete="current-password"
              value={values.password}
              onChange={(e) => handleChange("password", e.target.value)}
              onBlur={() => handleBlur("password")}
              placeholder="Nhập mật khẩu"
              aria-invalid={Boolean(touched.password && errors.password)}
              className={`h-11 w-full rounded-xl border bg-[#041015] pl-4 pr-11 text-sm text-white outline-none transition placeholder:text-slate-600 ${
                touched.password && errors.password
                  ? "border-rose-500/70 focus:border-rose-400"
                  : "border-white/10 focus:border-cyan-500/60"
              }`}
            />
            <button
              type="button"
              onClick={() => setShowPassword((s) => !s)}
              className="absolute right-3 top-3 text-slate-500 hover:text-slate-200"
              aria-label={showPassword ? "Ẩn mật khẩu" : "Hiện mật khẩu"}
            >
              {showPassword ? <EyeOff className="size-4" /> : <Eye className="size-4" />}
            </button>
          </div>
          {touched.password && errors.password && (
            <p className="mt-1.5 flex items-center gap-1.5 text-[11px] font-medium text-rose-400">
              <AlertCircle className="size-3.5 shrink-0" /> {errors.password}
            </p>
          )}
        </div>

        <button
          type="submit"
          disabled={loading}
          className="flex h-11 w-full items-center justify-center gap-2 rounded-xl bg-cyan-600 text-sm font-bold text-white shadow-lg shadow-cyan-950 transition hover:bg-cyan-500 disabled:opacity-60"
        >
          {loading && <Loader2 className="size-4 animate-spin" />}
          Đăng nhập
        </button>
      </form>

      <p className="mt-6 text-center text-xs text-slate-400">
        Chưa có tài khoản?{" "}
        <Link to="/register" className="font-bold text-cyan-400 hover:underline">
          Đăng ký miễn phí
        </Link>
      </p>
    </div>
  );
}
