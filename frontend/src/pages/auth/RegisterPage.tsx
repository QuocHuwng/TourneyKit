import axios from "axios";
import { useEffect, useRef, useState } from "react";
import { Link, useNavigate } from "react-router-dom";
import {
  AlertCircle,
  ArrowLeft,
  Check,
  CheckCircle2,
  Eye,
  EyeOff,
  Loader2,
  MailCheck,
  RefreshCw,
} from "lucide-react";
import {
  requestRegisterOtpApi,
  verifyRegisterOtpApi,
} from "@/features/auth/authApi";
import {
  type FieldErrors,
  getPasswordChecks,
  type RegisterFormValues,
  validateRegisterForm,
} from "@/features/auth/authValidation";
import { useAuthStore } from "@/stores/authStore";

function extractErrorMessage(err: unknown, fallback: string): string {
  if (axios.isAxiosError(err)) {
    const serverMsg = (err.response?.data as { message?: string } | undefined)?.message;
    if (serverMsg) return serverMsg;
    if (!err.response) {
      return "Không kết nối được Backend (:8080). Hãy chạy start-all.bat để bật cả Backend và Frontend.";
    }
  }
  return fallback;
}

export function RegisterPage() {
  const { setAuthSession } = useAuthStore();
  const navigate = useNavigate();

  const [step, setStep] = useState<"FORM" | "OTP" | "SUCCESS">("FORM");
  const [redirectCountdown, setRedirectCountdown] = useState(3);
  const [values, setValues] = useState<RegisterFormValues>({
    fullName: "",
    email: "",
    password: "",
    confirmPassword: "",
  });
  const [errors, setErrors] = useState<FieldErrors<RegisterFormValues>>({});
  const [touched, setTouched] = useState<Partial<Record<keyof RegisterFormValues, boolean>>>({});
  const [showPassword, setShowPassword] = useState(false);
  const [showConfirm, setShowConfirm] = useState(false);

  const [otpDigits, setOtpDigits] = useState<string[]>(["", "", "", "", "", ""]);
  const [otpError, setOtpError] = useState<string | null>(null);
  const [serverError, setServerError] = useState<string | null>(null);
  const [loading, setLoading] = useState(false);
  const [resendCooldown, setResendCooldown] = useState(0);
  const [devOtpPreview, setDevOtpPreview] = useState<string | null>(null);
  const [sentViaSmtp, setSentViaSmtp] = useState(false);

  const otpInputRefs = useRef<Array<HTMLInputElement | null>>([]);
  const passwordChecks = getPasswordChecks(values.password);

  useEffect(() => {
    if (resendCooldown <= 0) return;
    const timer = window.setInterval(() => {
      setResendCooldown((prev) => (prev <= 1 ? 0 : prev - 1));
    }, 1000);
    return () => window.clearInterval(timer);
  }, [resendCooldown]);

  useEffect(() => {
    if (step !== "SUCCESS") return;
    if (redirectCountdown <= 0) {
      navigate("/my-tournaments");
      return;
    }
    const timer = window.setTimeout(() => {
      setRedirectCountdown((prev) => prev - 1);
    }, 1000);
    return () => window.clearTimeout(timer);
  }, [step, redirectCountdown, navigate]);

  const handleChange = (field: keyof RegisterFormValues, value: string) => {
    const next = { ...values, [field]: value };
    setValues(next);
    setServerError(null);
    if (touched[field] || (field === "password" && touched.confirmPassword)) {
      setErrors(validateRegisterForm(next));
    }
  };

  const handleBlur = (field: keyof RegisterFormValues) => {
    setTouched((prev) => ({ ...prev, [field]: true }));
    setErrors(validateRegisterForm(values));
  };

  const requestOtp = async () => {
    setLoading(true);
    setServerError(null);
    setOtpError(null);
    try {
      const res = await requestRegisterOtpApi({
        fullName: values.fullName.trim(),
        email: values.email.trim(),
        password: values.password,
      });
      setSentViaSmtp(res.sentViaSmtp);
      setDevOtpPreview(res.devOtpPreview ?? null);
      setResendCooldown(res.resendCooldownSeconds || 60);
      setOtpDigits(["", "", "", "", "", ""]);
      setStep("OTP");
      setTimeout(() => otpInputRefs.current[0]?.focus(), 50);
    } catch (err) {
      setServerError(extractErrorMessage(err, "Không thể gửi mã OTP. Vui lòng thử lại."));
    } finally {
      setLoading(false);
    }
  };

  const handleSubmitForm = async (e: React.FormEvent) => {
    e.preventDefault();
    setTouched({
      fullName: true,
      email: true,
      password: true,
      confirmPassword: true,
    });
    const validationErrors = validateRegisterForm(values);
    setErrors(validationErrors);
    if (Object.keys(validationErrors).length > 0) return;
    await requestOtp();
  };

  const handleOtpDigitChange = (idx: number, raw: string) => {
    const digit = raw.replace(/\D/g, "").slice(-1);
    const next = [...otpDigits];
    next[idx] = digit;
    setOtpDigits(next);
    setOtpError(null);
    if (digit && idx < 5) {
      otpInputRefs.current[idx + 1]?.focus();
    }
  };

  const handleOtpKeyDown = (idx: number, e: React.KeyboardEvent<HTMLInputElement>) => {
    if (e.key === "Backspace" && !otpDigits[idx] && idx > 0) {
      otpInputRefs.current[idx - 1]?.focus();
    }
  };

  const handleOtpPaste = (e: React.ClipboardEvent<HTMLInputElement>) => {
    e.preventDefault();
    const digits = e.clipboardData.getData("text").replace(/\D/g, "").slice(0, 6);
    if (!digits) return;
    const next = Array.from({ length: 6 }, (_, i) => digits[i] || "");
    setOtpDigits(next);
    setOtpError(null);
    const focusIdx = Math.min(5, digits.length);
    otpInputRefs.current[focusIdx]?.focus();
  };

  const handleVerifyOtp = async (e: React.FormEvent) => {
    e.preventDefault();
    const code = otpDigits.join("");
    if (!/^\d{6}$/.test(code)) {
      setOtpError("Vui lòng nhập đủ 6 chữ số của mã OTP.");
      return;
    }

    setLoading(true);
    setOtpError(null);
    try {
      const auth = await verifyRegisterOtpApi({
        email: values.email.trim(),
        otpCode: code,
      });
      setAuthSession({
        id: auth.user.id,
        fullName: auth.user.fullName,
        email: auth.user.email,
        accessToken: auth.accessToken,
        systemRole: auth.user.systemRole === "ADMIN" ? "ADMIN" : "USER",
      });
      setRedirectCountdown(3);
      setStep("SUCCESS");
    } catch (err) {
      setOtpError(extractErrorMessage(err, "Mã OTP không chính xác hoặc đã hết hạn."));
    } finally {
      setLoading(false);
    }
  };

  const inputClass = (field: keyof RegisterFormValues) =>
    `mt-1 h-10 w-full rounded-xl border bg-[#041015] px-4 text-sm text-white outline-none transition placeholder:text-slate-600 ${
      touched[field] && errors[field]
        ? "border-rose-500/70 focus:border-rose-400"
        : "border-white/10 focus:border-cyan-500/60"
    }`;

  if (step === "SUCCESS") {
    return (
      <div className="py-4 text-center">
        <div className="mx-auto mb-4 flex size-16 items-center justify-center rounded-2xl bg-emerald-500/15 text-emerald-400 ring-4 ring-emerald-500/10">
          <CheckCircle2 className="size-9" />
        </div>
        <h1 className="text-2xl font-extrabold text-white">Đăng ký thành công!</h1>
        <p className="mt-2 text-xs leading-5 text-slate-300">
          Chào mừng <b className="text-white">{values.fullName.trim()}</b>! Email{" "}
          <b className="text-cyan-300">{values.email.trim()}</b> đã được xác thực và tài khoản TourneyKit của bạn đã sẵn sàng.
        </p>
        <p className="mt-4 text-[11px] text-slate-400">
          Tự động chuyển sang trang <b className="text-white">Giải của tôi</b> sau{" "}
          <b className="text-cyan-400">{redirectCountdown}s</b>...
        </p>
        <div className="mt-6 flex flex-col gap-2.5 sm:flex-row sm:justify-center">
          <button
            type="button"
            onClick={() => navigate("/my-tournaments")}
            className="rounded-xl bg-cyan-600 px-5 py-2.5 text-xs font-bold text-white hover:bg-cyan-500"
          >
            Vào Giải của tôi ngay
          </button>
          <button
            type="button"
            onClick={() => navigate("/")}
            className="rounded-xl border border-white/10 px-5 py-2.5 text-xs font-semibold text-slate-300 hover:border-cyan-400/40 hover:text-white"
          >
            Về trang chủ
          </button>
        </div>
      </div>
    );
  }

  if (step === "OTP") {
    return (
      <div>
        <button
          type="button"
          onClick={() => setStep("FORM")}
          className="mb-4 inline-flex items-center gap-1.5 text-xs font-semibold text-slate-400 hover:text-white"
        >
          <ArrowLeft className="size-3.5" /> Sửa thông tin đăng ký
        </button>

        <div className="mb-4 flex size-12 items-center justify-center rounded-2xl bg-cyan-500/15 text-cyan-400">
          <MailCheck className="size-6" />
        </div>

        <h1 className="text-2xl font-extrabold text-white">Xác thực mã OTP qua Email</h1>
        <p className="mt-1.5 text-xs leading-5 text-slate-400">
          {sentViaSmtp
            ? "Chúng tôi đã gửi mã xác thực gồm 6 chữ số tới email "
            : "Hệ thống đã tạo mã OTP xác thực cho email "}
          <b className="text-white">{values.email.trim()}</b>. Mã có hiệu lực trong 5 phút.
        </p>

        {devOtpPreview && (
          <div className="mt-4 rounded-xl border border-amber-400/30 bg-amber-400/[.08] p-3.5 text-xs text-amber-200">
            <div className="font-bold">Chế độ Local Dev (chưa cấu hình SMTP Gmail):</div>
            <p className="mt-1">
              Mã OTP test của bạn là:{" "}
              <button
                type="button"
                onClick={() => setOtpDigits(devOtpPreview.split(""))}
                className="rounded-md bg-amber-400/20 px-2 py-0.5 font-mono text-sm font-extrabold tracking-widest text-amber-100 hover:bg-amber-400/30"
                title="Bấm để điền nhanh"
              >
                {devOtpPreview}
              </button>{" "}
              <span className="text-[11px] text-amber-300/80">(bấm mã để điền nhanh)</span>
            </p>
          </div>
        )}

        <form onSubmit={handleVerifyOtp} noValidate className="mt-6 space-y-5">
          <div>
            <label className="mb-2 block text-xs font-semibold text-slate-300">
              Nhập mã OTP (6 chữ số) *
            </label>
            <div className="grid grid-cols-6 gap-2">
              {otpDigits.map((digit, idx) => (
                <input
                  key={idx}
                  ref={(el) => {
                    otpInputRefs.current[idx] = el;
                  }}
                  type="text"
                  inputMode="numeric"
                  maxLength={1}
                  value={digit}
                  onChange={(e) => handleOtpDigitChange(idx, e.target.value)}
                  onKeyDown={(e) => handleOtpKeyDown(idx, e)}
                  onPaste={handleOtpPaste}
                  aria-label={`Chữ số OTP thứ ${idx + 1}`}
                  className={`h-12 w-full rounded-xl border bg-[#041015] text-center font-mono text-lg font-extrabold text-white outline-none transition ${
                    otpError
                      ? "border-rose-500/70 focus:border-rose-400"
                      : "border-white/15 focus:border-cyan-400"
                  }`}
                />
              ))}
            </div>
            {otpError && (
              <p className="mt-2 flex items-center gap-1.5 text-[11px] font-medium text-rose-400">
                <AlertCircle className="size-3.5 shrink-0" /> {otpError}
              </p>
            )}
          </div>

          <button
            type="submit"
            disabled={loading}
            className="flex h-11 w-full items-center justify-center gap-2 rounded-xl bg-cyan-600 text-sm font-bold text-white shadow-lg shadow-cyan-950 transition hover:bg-cyan-500 disabled:opacity-60"
          >
            {loading && <Loader2 className="size-4 animate-spin" />}
            Xác nhận & Hoàn tất đăng ký
          </button>
        </form>

        <div className="mt-5 flex items-center justify-between border-t border-white/[.08] pt-4 text-xs">
          <span className="text-slate-400">Chưa nhận được mã?</span>
          <button
            type="button"
            disabled={resendCooldown > 0 || loading}
            onClick={requestOtp}
            className="inline-flex items-center gap-1.5 font-bold text-cyan-400 hover:underline disabled:cursor-not-allowed disabled:text-slate-500"
          >
            <RefreshCw className="size-3.5" />
            {resendCooldown > 0 ? `Gửi lại sau ${resendCooldown}s` : "Gửi lại mã OTP"}
          </button>
        </div>
      </div>
    );
  }

  return (
    <div>
      <h1 className="text-2xl font-extrabold text-white">Tạo tài khoản mới</h1>
      <p className="mt-1.5 text-xs text-slate-400">
        Nhập thông tin và xác thực mã OTP gửi về email để kích hoạt tài khoản TourneyKit.
      </p>

      {serverError && (
        <div className="mt-4 flex items-start gap-2 rounded-xl border border-rose-500/35 bg-rose-500/10 p-3 text-xs text-rose-200">
          <AlertCircle className="mt-0.5 size-4 shrink-0 text-rose-400" />
          <span>{serverError}</span>
        </div>
      )}

      <form onSubmit={handleSubmitForm} noValidate className="mt-4 space-y-3">
        <div>
          <label className="block text-xs font-semibold text-slate-300" htmlFor="reg-name">
            Họ và tên *
          </label>
          <input
            id="reg-name"
            autoComplete="name"
            value={values.fullName}
            onChange={(e) => handleChange("fullName", e.target.value)}
            onBlur={() => handleBlur("fullName")}
            placeholder="Nguyễn Quốc Hưng"
            aria-invalid={Boolean(touched.fullName && errors.fullName)}
            className={inputClass("fullName")}
          />
          {touched.fullName && errors.fullName && (
            <p className="mt-1.5 flex items-center gap-1.5 text-[11px] font-medium text-rose-400">
              <AlertCircle className="size-3.5 shrink-0" /> {errors.fullName}
            </p>
          )}
        </div>

        <div>
          <label className="block text-xs font-semibold text-slate-300" htmlFor="reg-email">
            Email *
          </label>
          <input
            id="reg-email"
            type="email"
            autoComplete="email"
            value={values.email}
            onChange={(e) => handleChange("email", e.target.value)}
            onBlur={() => handleBlur("email")}
            placeholder="ban@company.vn"
            aria-invalid={Boolean(touched.email && errors.email)}
            className={inputClass("email")}
          />
          {touched.email && errors.email && (
            <p className="mt-1.5 flex items-center gap-1.5 text-[11px] font-medium text-rose-400">
              <AlertCircle className="size-3.5 shrink-0" /> {errors.email}
            </p>
          )}
        </div>

        <div>
          <label className="block text-xs font-semibold text-slate-300" htmlFor="reg-password">
            Mật khẩu *
          </label>
          <div className="relative mt-1">
            <input
              id="reg-password"
              type={showPassword ? "text" : "password"}
              autoComplete="new-password"
              value={values.password}
              onChange={(e) => handleChange("password", e.target.value)}
              onBlur={() => handleBlur("password")}
              placeholder="Ít nhất 8 ký tự (Hoa, thường, số)"
              aria-invalid={Boolean(touched.password && errors.password)}
              className={`h-10 w-full rounded-xl border bg-[#041015] pl-4 pr-11 text-sm text-white outline-none transition placeholder:text-slate-600 ${
                touched.password && errors.password
                  ? "border-rose-500/70 focus:border-rose-400"
                  : "border-white/10 focus:border-cyan-500/60"
              }`}
            />
            <button
              type="button"
              onClick={() => setShowPassword((s) => !s)}
              className="absolute right-3 top-2.5 text-slate-500 hover:text-slate-200"
              aria-label={showPassword ? "Ẩn mật khẩu" : "Hiện mật khẩu"}
            >
              {showPassword ? <EyeOff className="size-4" /> : <Eye className="size-4" />}
            </button>
          </div>

          <div className="mt-2 grid grid-cols-2 gap-1.5 text-[10px]">
            {[
              { ok: passwordChecks.minLength, label: "Ít nhất 8 ký tự" },
              { ok: passwordChecks.hasUpper, label: "Có chữ in hoa (A-Z)" },
              { ok: passwordChecks.hasLower, label: "Có chữ thường (a-z)" },
              { ok: passwordChecks.hasDigit, label: "Có chữ số (0-9)" },
            ].map((rule) => (
              <span
                key={rule.label}
                className={`inline-flex items-center gap-1 ${
                  rule.ok ? "font-semibold text-emerald-400" : "text-slate-500"
                }`}
              >
                <Check className={`size-3 ${rule.ok ? "opacity-100" : "opacity-30"}`} />
                {rule.label}
              </span>
            ))}
          </div>

          {touched.password && errors.password && (
            <p className="mt-1.5 flex items-center gap-1.5 text-[11px] font-medium text-rose-400">
              <AlertCircle className="size-3.5 shrink-0" /> {errors.password}
            </p>
          )}
        </div>

        <div>
          <label className="block text-xs font-semibold text-slate-300" htmlFor="reg-confirm">
            Xác nhận mật khẩu *
          </label>
          <div className="relative mt-1">
            <input
              id="reg-confirm"
              type={showConfirm ? "text" : "password"}
              autoComplete="new-password"
              value={values.confirmPassword}
              onChange={(e) => handleChange("confirmPassword", e.target.value)}
              onBlur={() => handleBlur("confirmPassword")}
              placeholder="Nhập lại mật khẩu"
              aria-invalid={Boolean(touched.confirmPassword && errors.confirmPassword)}
              className={`h-10 w-full rounded-xl border bg-[#041015] pl-4 pr-11 text-sm text-white outline-none transition placeholder:text-slate-600 ${
                touched.confirmPassword && errors.confirmPassword
                  ? "border-rose-500/70 focus:border-rose-400"
                  : "border-white/10 focus:border-cyan-500/60"
              }`}
            />
            <button
              type="button"
              onClick={() => setShowConfirm((s) => !s)}
              className="absolute right-3 top-2.5 text-slate-500 hover:text-slate-200"
              aria-label={showConfirm ? "Ẩn mật khẩu xác nhận" : "Hiện mật khẩu xác nhận"}
            >
              {showConfirm ? <EyeOff className="size-4" /> : <Eye className="size-4" />}
            </button>
          </div>
          {touched.confirmPassword && errors.confirmPassword && (
            <p className="mt-1.5 flex items-center gap-1.5 text-[11px] font-medium text-rose-400">
              <AlertCircle className="size-3.5 shrink-0" /> {errors.confirmPassword}
            </p>
          )}
        </div>

        <button
          type="submit"
          disabled={loading}
          className="flex h-11 w-full items-center justify-center gap-2 rounded-xl bg-cyan-600 text-sm font-bold text-white shadow-lg shadow-cyan-950 transition hover:bg-cyan-500 disabled:opacity-60"
        >
          {loading && <Loader2 className="size-4 animate-spin" />}
          Gửi mã OTP xác thực
        </button>
      </form>

      <p className="mt-4 text-center text-xs text-slate-400">
        Đã có tài khoản?{" "}
        <Link to="/login" className="font-bold text-cyan-400 hover:underline">
          Đăng nhập ngay
        </Link>
      </p>
    </div>
  );
}
