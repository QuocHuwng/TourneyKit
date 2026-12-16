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
  KeyRound,
  Loader2,
  MailCheck,
  RefreshCw,
} from "lucide-react";
import {
  requestForgotPasswordOtpApi,
  resetPasswordWithOtpApi,
} from "@/features/auth/authApi";
import { getPasswordChecks } from "@/features/auth/authValidation";

const EMAIL_REGEX = /^[^\s@]+@[^\s@]+\.[^\s@]{2,}$/;

function extractError(err: unknown, fallback: string): string {
  if (axios.isAxiosError(err)) {
    const msg = (err.response?.data as { message?: string } | undefined)?.message;
    if (msg) return msg;
    if (!err.response) {
      return "Không kết nối được Backend (:8080). Hãy kiểm tra cửa sổ Backend đang chạy.";
    }
  }
  return fallback;
}

export function ForgotPasswordPage() {
  const navigate = useNavigate();

  const [step, setStep] = useState<"EMAIL" | "RESET" | "SUCCESS">("EMAIL");
  const [email, setEmail] = useState("");
  const [emailError, setEmailError] = useState<string | null>(null);

  const [otpDigits, setOtpDigits] = useState<string[]>(["", "", "", "", "", ""]);
  const [newPassword, setNewPassword] = useState("");
  const [confirmPassword, setConfirmPassword] = useState("");
  const [showNew, setShowNew] = useState(false);
  const [showConfirm, setShowConfirm] = useState(false);

  const [formError, setFormError] = useState<string | null>(null);
  const [loading, setLoading] = useState(false);
  const [resendCooldown, setResendCooldown] = useState(0);
  const [sentViaSmtp, setSentViaSmtp] = useState(false);
  const [devOtpPreview, setDevOtpPreview] = useState<string | null>(null);

  const otpInputRefs = useRef<Array<HTMLInputElement | null>>([]);
  const checks = getPasswordChecks(newPassword);

  useEffect(() => {
    if (resendCooldown <= 0) return;
    const timer = window.setInterval(() => {
      setResendCooldown((prev) => (prev <= 1 ? 0 : prev - 1));
    }, 1000);
    return () => window.clearInterval(timer);
  }, [resendCooldown]);

  const sendOtp = async () => {
    const trimmed = email.trim();
    if (!trimmed) {
      setEmailError("Vui lòng nhập email đã đăng ký.");
      return;
    }
    if (!EMAIL_REGEX.test(trimmed)) {
      setEmailError("Định dạng email không hợp lệ.");
      return;
    }
    setEmailError(null);
    setFormError(null);
    setLoading(true);
    try {
      const res = await requestForgotPasswordOtpApi(trimmed);
      setSentViaSmtp(res.sentViaSmtp);
      setDevOtpPreview(res.devOtpPreview ?? null);
      setResendCooldown(res.resendCooldownSeconds || 60);
      setOtpDigits(["", "", "", "", "", ""]);
      setStep("RESET");
      setTimeout(() => otpInputRefs.current[0]?.focus(), 50);
    } catch (err) {
      setFormError(extractError(err, "Không thể gửi mã OTP đặt lại mật khẩu."));
    } finally {
      setLoading(false);
    }
  };

  const handleRequestSubmit = async (e: React.FormEvent) => {
    e.preventDefault();
    await sendOtp();
  };

  const handleOtpDigitChange = (idx: number, raw: string) => {
    const digit = raw.replace(/\D/g, "").slice(-1);
    const next = [...otpDigits];
    next[idx] = digit;
    setOtpDigits(next);
    setFormError(null);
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
    setOtpDigits(Array.from({ length: 6 }, (_, i) => digits[i] || ""));
    setFormError(null);
    otpInputRefs.current[Math.min(5, digits.length)]?.focus();
  };

  const handleResetSubmit = async (e: React.FormEvent) => {
    e.preventDefault();
    const otpCode = otpDigits.join("");
    if (!/^\d{6}$/.test(otpCode)) {
      setFormError("Vui lòng nhập đủ 6 chữ số của mã OTP.");
      return;
    }
    if (!checks.minLength || !checks.hasUpper || !checks.hasLower || !checks.hasDigit) {
      setFormError("Mật khẩu mới phải từ 8 ký tự, gồm chữ hoa, chữ thường và chữ số.");
      return;
    }
    if (confirmPassword !== newPassword) {
      setFormError("Mật khẩu xác nhận không khớp.");
      return;
    }

    setLoading(true);
    setFormError(null);
    try {
      await resetPasswordWithOtpApi({
        email: email.trim(),
        otpCode,
        newPassword,
      });
      setStep("SUCCESS");
    } catch (err) {
      setFormError(extractError(err, "Không thể đặt lại mật khẩu. Vui lòng kiểm tra mã OTP."));
    } finally {
      setLoading(false);
    }
  };

  if (step === "SUCCESS") {
    return (
      <div className="py-4 text-center">
        <div className="mx-auto mb-4 flex size-16 items-center justify-center rounded-2xl bg-emerald-500/15 text-emerald-400 ring-4 ring-emerald-500/10">
          <CheckCircle2 className="size-9" />
        </div>
        <h1 className="text-2xl font-extrabold text-white">Đặt lại mật khẩu thành công!</h1>
        <p className="mt-2 text-xs leading-5 text-slate-300">
          Mật khẩu mới cho tài khoản <b className="text-cyan-300">{email.trim()}</b> đã được cập nhật. Bạn có thể đăng nhập lại ngay bây giờ.
        </p>
        <button
          type="button"
          onClick={() => navigate("/login")}
          className="mt-6 w-full rounded-xl bg-cyan-600 py-3 text-sm font-bold text-white hover:bg-cyan-500"
        >
          Đăng nhập ngay
        </button>
      </div>
    );
  }

  if (step === "RESET") {
    return (
      <div>
        <button
          type="button"
          onClick={() => setStep("EMAIL")}
          className="mb-4 inline-flex items-center gap-1.5 text-xs font-semibold text-slate-400 hover:text-white"
        >
          <ArrowLeft className="size-3.5" /> Đổi email khác
        </button>

        <div className="mb-3 flex size-11 items-center justify-center rounded-2xl bg-cyan-500/15 text-cyan-400">
          <MailCheck className="size-5" />
        </div>
        <h1 className="text-2xl font-extrabold text-white">Nhập OTP & Mật khẩu mới</h1>
        <p className="mt-1.5 text-xs leading-5 text-slate-400">
          {sentViaSmtp ? "Mã OTP 6 chữ số đã được gửi về " : "Mã OTP 6 chữ số đã được tạo cho "}
          <b className="text-white">{email.trim()}</b> (hiệu lực 5 phút).
        </p>

        {devOtpPreview && (
          <div className="mt-3 rounded-xl border border-amber-400/30 bg-amber-400/[.08] p-3 text-xs text-amber-200">
            Mã OTP local dev:{" "}
            <button
              type="button"
              onClick={() => setOtpDigits(devOtpPreview.split(""))}
              className="rounded bg-amber-400/20 px-2 py-0.5 font-mono font-extrabold tracking-widest text-amber-100"
            >
              {devOtpPreview}
            </button>
          </div>
        )}

        {formError && (
          <div className="mt-4 flex items-start gap-2 rounded-xl border border-rose-500/35 bg-rose-500/10 p-3 text-xs text-rose-200">
            <AlertCircle className="mt-0.5 size-4 shrink-0 text-rose-400" />
            <span>{formError}</span>
          </div>
        )}

        <form onSubmit={handleResetSubmit} noValidate className="mt-5 space-y-4">
          <div>
            <label className="mb-2 block text-xs font-semibold text-slate-300">
              Mã OTP (6 chữ số) *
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
                  className="h-12 w-full rounded-xl border border-white/15 bg-[#041015] text-center font-mono text-lg font-extrabold text-white outline-none focus:border-cyan-400"
                />
              ))}
            </div>
          </div>

          <div>
            <label className="block text-xs font-semibold text-slate-300" htmlFor="reset-new-pw">
              Mật khẩu mới *
            </label>
            <div className="relative mt-1.5">
              <input
                id="reset-new-pw"
                type={showNew ? "text" : "password"}
                value={newPassword}
                onChange={(e) => {
                  setNewPassword(e.target.value);
                  setFormError(null);
                }}
                placeholder="Ít nhất 8 ký tự (Hoa, thường, số)"
                className="h-11 w-full rounded-xl border border-white/10 bg-[#041015] pl-4 pr-11 text-sm text-white outline-none focus:border-cyan-500/60"
              />
              <button
                type="button"
                onClick={() => setShowNew((s) => !s)}
                className="absolute right-3 top-3 text-slate-500 hover:text-slate-200"
              >
                {showNew ? <EyeOff className="size-4" /> : <Eye className="size-4" />}
              </button>
            </div>
            <div className="mt-2 grid grid-cols-2 gap-1.5 text-[10px]">
              {[
                { ok: checks.minLength, label: "Ít nhất 8 ký tự" },
                { ok: checks.hasUpper, label: "Có chữ in hoa (A-Z)" },
                { ok: checks.hasLower, label: "Có chữ thường (a-z)" },
                { ok: checks.hasDigit, label: "Có chữ số (0-9)" },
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
          </div>

          <div>
            <label className="block text-xs font-semibold text-slate-300" htmlFor="reset-confirm-pw">
              Xác nhận mật khẩu mới *
            </label>
            <div className="relative mt-1.5">
              <input
                id="reset-confirm-pw"
                type={showConfirm ? "text" : "password"}
                value={confirmPassword}
                onChange={(e) => {
                  setConfirmPassword(e.target.value);
                  setFormError(null);
                }}
                placeholder="Nhập lại mật khẩu mới"
                className="h-11 w-full rounded-xl border border-white/10 bg-[#041015] pl-4 pr-11 text-sm text-white outline-none focus:border-cyan-500/60"
              />
              <button
                type="button"
                onClick={() => setShowConfirm((s) => !s)}
                className="absolute right-3 top-3 text-slate-500 hover:text-slate-200"
              >
                {showConfirm ? <EyeOff className="size-4" /> : <Eye className="size-4" />}
              </button>
            </div>
          </div>

          <button
            type="submit"
            disabled={loading}
            className="flex h-11 w-full items-center justify-center gap-2 rounded-xl bg-cyan-600 text-sm font-bold text-white shadow-lg shadow-cyan-950 hover:bg-cyan-500 disabled:opacity-60"
          >
            {loading && <Loader2 className="size-4 animate-spin" />}
            Xác nhận đặt lại mật khẩu
          </button>
        </form>

        <div className="mt-4 flex items-center justify-between border-t border-white/[.08] pt-4 text-xs">
          <span className="text-slate-400">Chưa nhận được mã?</span>
          <button
            type="button"
            disabled={resendCooldown > 0 || loading}
            onClick={sendOtp}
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
      <div className="mb-4 flex size-12 items-center justify-center rounded-2xl bg-cyan-500/15 text-cyan-400">
        <KeyRound className="size-6" />
      </div>
      <h1 className="text-2xl font-extrabold text-white">Quên mật khẩu?</h1>
      <p className="mt-1.5 text-xs leading-5 text-slate-400">
        Nhập email đã đăng ký, hệ thống sẽ gửi mã OTP 6 chữ số để bạn đặt lại mật khẩu mới.
      </p>

      {formError && (
        <div className="mt-4 flex items-start gap-2 rounded-xl border border-rose-500/35 bg-rose-500/10 p-3 text-xs text-rose-200">
          <AlertCircle className="mt-0.5 size-4 shrink-0 text-rose-400" />
          <span>{formError}</span>
        </div>
      )}

      <form onSubmit={handleRequestSubmit} noValidate className="mt-6 space-y-4">
        <div>
          <label className="block text-xs font-semibold text-slate-300" htmlFor="forgot-email">
            Email tài khoản *
          </label>
          <input
            id="forgot-email"
            type="email"
            autoComplete="email"
            value={email}
            onChange={(e) => {
              setEmail(e.target.value);
              setEmailError(null);
              setFormError(null);
            }}
            placeholder="ban@gmail.com"
            className={`mt-1.5 h-11 w-full rounded-xl border bg-[#041015] px-4 text-sm text-white outline-none transition placeholder:text-slate-600 ${
              emailError
                ? "border-rose-500/70 focus:border-rose-400"
                : "border-white/10 focus:border-cyan-500/60"
            }`}
          />
          {emailError && (
            <p className="mt-1.5 flex items-center gap-1.5 text-[11px] font-medium text-rose-400">
              <AlertCircle className="size-3.5 shrink-0" /> {emailError}
            </p>
          )}
        </div>

        <button
          type="submit"
          disabled={loading}
          className="flex h-11 w-full items-center justify-center gap-2 rounded-xl bg-cyan-600 text-sm font-bold text-white shadow-lg shadow-cyan-950 hover:bg-cyan-500 disabled:opacity-60"
        >
          {loading && <Loader2 className="size-4 animate-spin" />}
          Gửi mã OTP đặt lại mật khẩu
        </button>
      </form>

      <p className="mt-6 text-center text-xs text-slate-400">
        Nhớ mật khẩu rồi?{" "}
        <Link to="/login" className="font-bold text-cyan-400 hover:underline">
          Quay lại đăng nhập
        </Link>
      </p>
    </div>
  );
}
