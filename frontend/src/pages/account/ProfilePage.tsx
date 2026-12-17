import axios from "axios";
import { useEffect, useRef, useState } from "react";
import { Navigate, useNavigate } from "react-router-dom";
import {
  AlertCircle,
  Camera,
  CheckCircle2,
  Eye,
  EyeOff,
  KeyRound,
  Loader2,
  LogOut,
  Shield,
  Trash2,
  User as UserIcon,
} from "lucide-react";
import {
  changePasswordApi,
  getMeApi,
  updateProfileApi,
  uploadAvatarApi,
} from "@/features/auth/authApi";
import {
  getPasswordChecks,
  validateChangePasswordForm,
  type ChangePasswordFormValues,
  type FieldErrors,
} from "@/features/auth/authValidation";
import { useAuthStore } from "@/stores/authStore";

function extractErr(err: unknown, fallback: string): string {
  if (axios.isAxiosError(err)) {
    const msg = (err.response?.data as { message?: string } | undefined)?.message;
    if (msg) return msg;
  }
  return fallback;
}

function withCacheBust(url: string): string {
  const sep = url.includes("?") ? "&" : "?";
  return `${url}${sep}v=${Date.now()}`;
}

function preloadImage(url: string): Promise<void> {
  return new Promise((resolve) => {
    const img = new Image();
    img.onload = () => resolve();
    img.onerror = () => resolve();
    img.src = url;
  });
}

export function ProfilePage() {
  const { user, isAuthenticated, updateUserProfile, logout } = useAuthStore();
  const navigate = useNavigate();
  const fileInputRef = useRef<HTMLInputElement | null>(null);

  const [fullName, setFullName] = useState(user?.fullName ?? "");
  const [avatarPreviewUrl, setAvatarPreviewUrl] = useState<string | null>(null);
  const [profileSaving, setProfileSaving] = useState(false);
  const [avatarUploading, setAvatarUploading] = useState(false);
  const [profileError, setProfileError] = useState<string | null>(null);
  const [profileSuccess, setProfileSuccess] = useState<string | null>(null);

  const [currentPassword, setCurrentPassword] = useState("");
  const [newPassword, setNewPassword] = useState("");
  const [confirmPassword, setConfirmPassword] = useState("");
  const [showCurrent, setShowCurrent] = useState(false);
  const [showNew, setShowNew] = useState(false);
  const [pwSaving, setPwSaving] = useState(false);
  const [pwError, setPwError] = useState<string | null>(null);
  const [pwTouched, setPwTouched] = useState<Partial<Record<keyof ChangePasswordFormValues, boolean>>>({});
  const [pwSubmitted, setPwSubmitted] = useState(false);

  const pwChecks = getPasswordChecks(newPassword);
  const pwAllErrors: FieldErrors<ChangePasswordFormValues> = validateChangePasswordForm({
    currentPassword,
    newPassword,
    confirmPassword,
  });
  const getPwFieldError = (field: keyof ChangePasswordFormValues) =>
    pwSubmitted || pwTouched[field] ? pwAllErrors[field] : undefined;

  // Sync latest profile from Backend on mount
  useEffect(() => {
    if (!isAuthenticated) return;
    let active = true;
    getMeApi()
      .then((me) => {
        if (!active) return;
        setFullName(me.fullName);
        updateUserProfile({ fullName: me.fullName, avatarUrl: me.avatarUrl ?? null });
      })
      .catch(() => {
        // Ignore silent sync error
      });
    return () => {
      active = false;
    };
  }, [isAuthenticated, updateUserProfile]);

  if (!isAuthenticated || !user) {
    return <Navigate to="/login" replace />;
  }

  const handleSaveName = async (e: React.FormEvent) => {
    e.preventDefault();
    setProfileError(null);
    setProfileSuccess(null);
    const trimmed = fullName.trim();
    if (trimmed.length < 2) {
      setProfileError("Họ tên phải có ít nhất 2 ký tự.");
      return;
    }

    setProfileSaving(true);
    try {
      const updated = await updateProfileApi({ fullName: trimmed });
      updateUserProfile({ fullName: updated.fullName, avatarUrl: updated.avatarUrl ?? null });
      setProfileSuccess("Đã cập nhật tên hiển thị thành công.");
    } catch (err) {
      setProfileError(extractErr(err, "Không thể cập nhật thông tin cá nhân."));
    } finally {
      setProfileSaving(false);
    }
  };

  const handleAvatarSelected = async (e: React.ChangeEvent<HTMLInputElement>) => {
    const file = e.target.files?.[0];
    e.target.value = "";
    if (!file) return;

    setProfileError(null);
    setProfileSuccess(null);

    if (!file.type.startsWith("image/")) {
      setProfileError("Vui lòng chọn tệp hình ảnh (JPG, PNG, WEBP, GIF).");
      return;
    }
    if (file.size > 2 * 1024 * 1024) {
      setProfileError("Kích thước ảnh đại diện tối đa 2MB.");
      return;
    }

    const localObjectUrl = URL.createObjectURL(file);
    setAvatarPreviewUrl(localObjectUrl);
    setAvatarUploading(true);
    try {
      const updated = await uploadAvatarApi(file);
      const freshUrl = updated.avatarUrl ? withCacheBust(updated.avatarUrl) : null;
      if (freshUrl) {
        await preloadImage(freshUrl);
      }
      updateUserProfile({
        fullName: updated.fullName,
        avatarUrl: freshUrl,
      });
      setProfileSuccess("Đã cập nhật ảnh đại diện thành công.");
    } catch (err) {
      setProfileError(extractErr(err, "Không thể tải ảnh đại diện lên máy chủ."));
    } finally {
      setAvatarUploading(false);
      setAvatarPreviewUrl(null);
      URL.revokeObjectURL(localObjectUrl);
    }
  };

  const handleRemoveAvatar = async () => {
    setProfileError(null);
    setProfileSuccess(null);
    setAvatarUploading(true);
    try {
      const updated = await updateProfileApi({ fullName: user.fullName, avatarUrl: "" });
      updateUserProfile({ fullName: updated.fullName, avatarUrl: null });
      setProfileSuccess("Đã xóa ảnh đại diện.");
    } catch (err) {
      setProfileError(extractErr(err, "Không thể xóa ảnh đại diện."));
    } finally {
      setAvatarUploading(false);
    }
  };

  const handleChangePassword = async (e: React.FormEvent) => {
    e.preventDefault();
    setPwError(null);
    setPwSubmitted(true);

    const validationErrors = validateChangePasswordForm({
      currentPassword,
      newPassword,
      confirmPassword,
    });
    if (Object.keys(validationErrors).length > 0) {
      return;
    }

    setPwSaving(true);
    try {
      await changePasswordApi({ currentPassword, newPassword });
      // Auto logout and redirect to /login after password change
      logout();
      navigate("/login", {
        replace: true,
        state: {
          notice: "Đổi mật khẩu thành công! Vui lòng đăng nhập lại bằng mật khẩu mới.",
        },
      });
    } catch (err) {
      setPwError(extractErr(err, "Không thể đổi mật khẩu. Vui lòng thử lại."));
    } finally {
      setPwSaving(false);
    }
  };

  const handleLogout = () => {
    logout();
    navigate("/login", { replace: true });
  };

  return (
    <main className="mx-auto max-w-3xl px-5 py-10 lg:px-8">
      <div className="mb-8">
        <p className="text-[11px] font-bold uppercase tracking-[.16em] text-cyan-400">
          Tài khoản cá nhân
        </p>
        <h1 className="mt-1 text-2xl font-extrabold tracking-tight text-white sm:text-3xl">
          Hồ sơ của tôi
        </h1>
        <p className="mt-1 text-xs text-slate-400">
          Quản lý ảnh đại diện, tên hiển thị, mật khẩu và phiên đăng nhập của bạn.
        </p>
      </div>

      <div className="space-y-6">
        {/* Card 1: Avatar + Full Name */}
        <section className="rounded-2xl border border-white/[.08] bg-[#091a21] p-6">
          <div className="mb-5 flex items-center gap-2 text-sm font-bold text-white">
            <UserIcon className="size-4 text-cyan-400" /> Thông tin cá nhân & Ảnh đại diện
          </div>

          {profileError && (
            <div className="mb-4 flex items-start gap-2 rounded-xl border border-rose-500/30 bg-rose-500/10 px-4 py-3 text-xs text-rose-200">
              <AlertCircle className="mt-0.5 size-4 shrink-0 text-rose-400" />
              <span>{profileError}</span>
            </div>
          )}
          {profileSuccess && (
            <div className="mb-4 flex items-start gap-2 rounded-xl border border-emerald-400/25 bg-emerald-500/10 px-4 py-3 text-xs text-emerald-200">
              <CheckCircle2 className="mt-0.5 size-4 shrink-0 text-emerald-400" />
              <span>{profileSuccess}</span>
            </div>
          )}

          {/* Avatar row */}
          <div className="mb-6 flex flex-col items-start gap-5 border-b border-white/[.06] pb-6 sm:flex-row sm:items-center">
            <div className="relative">
              {avatarPreviewUrl || user.avatarUrl ? (
                <img
                  key={avatarPreviewUrl ?? user.avatarUrl ?? "avatar"}
                  src={avatarPreviewUrl ?? user.avatarUrl ?? ""}
                  alt={user.fullName}
                  className="size-20 rounded-full border-2 border-cyan-400/40 object-cover"
                />
              ) : (
                <div className="flex size-20 items-center justify-center rounded-full bg-gradient-to-br from-cyan-400 to-teal-500 text-2xl font-extrabold text-slate-950">
                  {user.initials}
                </div>
              )}
              {avatarUploading && (
                <div className="absolute inset-0 flex items-center justify-center rounded-full bg-black/60">
                  <Loader2 className="size-5 animate-spin text-cyan-300" />
                </div>
              )}
            </div>

            <div className="space-y-2">
              <div className="flex flex-wrap items-center gap-2">
                <span className="text-base font-bold text-white">{user.fullName}</span>
                {user.systemRole === "ADMIN" && (
                  <span className="inline-flex items-center gap-1 rounded-full bg-amber-400/15 px-2.5 py-0.5 text-[10px] font-bold text-amber-300">
                    <Shield className="size-3" /> ADMIN
                  </span>
                )}
              </div>
              <p className="text-xs text-slate-400">{user.email}</p>
              <div className="flex flex-wrap items-center gap-2 pt-1">
                <input
                  ref={fileInputRef}
                  type="file"
                  accept="image/png,image/jpeg,image/webp,image/gif"
                  onChange={handleAvatarSelected}
                  className="hidden"
                />
                <button
                  type="button"
                  disabled={avatarUploading}
                  onClick={() => fileInputRef.current?.click()}
                  className="inline-flex items-center gap-1.5 rounded-xl border border-cyan-500/35 bg-cyan-500/15 px-3.5 py-2 text-xs font-bold text-cyan-200 hover:bg-cyan-500/25 disabled:opacity-50"
                >
                  <Camera className="size-3.5" /> Đổi ảnh đại diện
                </button>
                {user.avatarUrl && (
                  <button
                    type="button"
                    disabled={avatarUploading}
                    onClick={handleRemoveAvatar}
                    className="inline-flex items-center gap-1.5 rounded-xl border border-white/10 bg-white/[.03] px-3 py-2 text-xs font-semibold text-slate-300 hover:border-rose-400/40 hover:text-rose-300 disabled:opacity-50"
                  >
                    <Trash2 className="size-3.5" /> Xóa ảnh
                  </button>
                )}
              </div>
              <p className="text-[11px] text-slate-500">Hỗ trợ JPG, PNG, WEBP, GIF — tối đa 2MB.</p>
            </div>
          </div>

          {/* Change Full Name form */}
          <form onSubmit={handleSaveName} className="space-y-4">
            <div className="grid gap-4 sm:grid-cols-2">
              <label className="block text-xs font-semibold text-slate-300">
                Tên hiển thị *
                <input
                  type="text"
                  value={fullName}
                  onChange={(e) => setFullName(e.target.value)}
                  maxLength={150}
                  required
                  className="mt-1.5 h-11 w-full rounded-xl border border-white/10 bg-[#041015] px-3.5 text-sm text-white outline-none focus:border-cyan-400/50"
                />
              </label>
              <label className="block text-xs font-semibold text-slate-400">
                Email đăng nhập
                <input
                  type="email"
                  value={user.email}
                  disabled
                  className="mt-1.5 h-11 w-full cursor-not-allowed rounded-xl border border-white/[.06] bg-white/[.02] px-3.5 text-sm text-slate-400"
                />
              </label>
            </div>
            <div className="flex justify-end">
              <button
                type="submit"
                disabled={profileSaving}
                className="inline-flex items-center gap-2 rounded-xl bg-cyan-600 px-5 py-2.5 text-xs font-bold text-white hover:bg-cyan-500 disabled:opacity-50"
              >
                {profileSaving && <Loader2 className="size-3.5 animate-spin" />}
                Lưu tên hiển thị
              </button>
            </div>
          </form>
        </section>

        {/* Card 2: Change Password */}
        <section className="rounded-2xl border border-white/[.08] bg-[#091a21] p-6">
          <div className="mb-1.5 flex items-center gap-2 text-sm font-bold text-white">
            <KeyRound className="size-4 text-cyan-400" /> Đổi mật khẩu
          </div>
          <p className="mb-5 text-xs text-slate-400">
            Sau khi đổi mật khẩu thành công, hệ thống sẽ tự động đăng xuất để bạn đăng nhập lại bằng mật khẩu mới.
          </p>

          {pwError && (
            <div className="mb-4 flex items-start gap-2 rounded-xl border border-rose-500/30 bg-rose-500/10 px-4 py-3 text-xs text-rose-200">
              <AlertCircle className="mt-0.5 size-4 shrink-0 text-rose-400" />
              <span>{pwError}</span>
            </div>
          )}

          <form onSubmit={handleChangePassword} noValidate className="space-y-4">
            <label className="block text-xs font-semibold text-slate-300">
              Mật khẩu hiện tại *
              <div className="relative mt-1.5">
                <input
                  type={showCurrent ? "text" : "password"}
                  value={currentPassword}
                  onChange={(e) => setCurrentPassword(e.target.value)}
                  onBlur={() => setPwTouched((t) => ({ ...t, currentPassword: true }))}
                  className={`h-11 w-full rounded-xl border bg-[#041015] pl-3.5 pr-10 text-sm text-white outline-none ${
                    getPwFieldError("currentPassword")
                      ? "border-rose-500/60 focus:border-rose-400"
                      : "border-white/10 focus:border-cyan-400/50"
                  }`}
                />
                <button
                  type="button"
                  onClick={() => setShowCurrent((v) => !v)}
                  className="absolute right-3 top-1/2 -translate-y-1/2 text-slate-400 hover:text-white"
                >
                  {showCurrent ? <EyeOff className="size-4" /> : <Eye className="size-4" />}
                </button>
              </div>
              {getPwFieldError("currentPassword") && (
                <p className="mt-1.5 text-[11px] font-medium text-rose-400">
                  {getPwFieldError("currentPassword")}
                </p>
              )}
            </label>

            <div className="grid gap-4 sm:grid-cols-2">
              <label className="block text-xs font-semibold text-slate-300">
                Mật khẩu mới *
                <div className="relative mt-1.5">
                  <input
                    type={showNew ? "text" : "password"}
                    value={newPassword}
                    onChange={(e) => setNewPassword(e.target.value)}
                    onBlur={() => setPwTouched((t) => ({ ...t, newPassword: true }))}
                    maxLength={100}
                    className={`h-11 w-full rounded-xl border bg-[#041015] pl-3.5 pr-10 text-sm text-white outline-none ${
                      getPwFieldError("newPassword")
                        ? "border-rose-500/60 focus:border-rose-400"
                        : "border-white/10 focus:border-cyan-400/50"
                    }`}
                  />
                  <button
                    type="button"
                    onClick={() => setShowNew((v) => !v)}
                    className="absolute right-3 top-1/2 -translate-y-1/2 text-slate-400 hover:text-white"
                  >
                    {showNew ? <EyeOff className="size-4" /> : <Eye className="size-4" />}
                  </button>
                </div>
                {getPwFieldError("newPassword") && (
                  <p className="mt-1.5 text-[11px] font-medium text-rose-400">
                    {getPwFieldError("newPassword")}
                  </p>
                )}
              </label>

              <label className="block text-xs font-semibold text-slate-300">
                Xác nhận mật khẩu mới *
                <input
                  type={showNew ? "text" : "password"}
                  value={confirmPassword}
                  onChange={(e) => setConfirmPassword(e.target.value)}
                  onBlur={() => setPwTouched((t) => ({ ...t, confirmPassword: true }))}
                  maxLength={100}
                  className={`mt-1.5 h-11 w-full rounded-xl border bg-[#041015] px-3.5 text-sm text-white outline-none ${
                    getPwFieldError("confirmPassword")
                      ? "border-rose-500/60 focus:border-rose-400"
                      : "border-white/10 focus:border-cyan-400/50"
                  }`}
                />
                {getPwFieldError("confirmPassword") && (
                  <p className="mt-1.5 text-[11px] font-medium text-rose-400">
                    {getPwFieldError("confirmPassword")}
                  </p>
                )}
              </label>
            </div>

            {/* Live password criteria checklist matching Register / Reset Password */}
            <div className="grid grid-cols-2 gap-x-4 gap-y-1.5 rounded-xl border border-white/[.06] bg-[#041015]/70 px-3.5 py-2.5 text-[11px] sm:grid-cols-4">
              {[
                { ok: pwChecks.minLength, label: "Ít nhất 8 ký tự" },
                { ok: pwChecks.hasUpper, label: "Có chữ hoa (A-Z)" },
                { ok: pwChecks.hasLower, label: "Có chữ thường (a-z)" },
                { ok: pwChecks.hasDigit, label: "Có chữ số (0-9)" },
              ].map((item) => (
                <div
                  key={item.label}
                  className={`flex items-center gap-1.5 font-medium ${
                    item.ok ? "text-emerald-400" : "text-slate-400"
                  }`}
                >
                  <CheckCircle2
                    className={`size-3.5 shrink-0 ${
                      item.ok ? "text-emerald-400" : "text-slate-600"
                    }`}
                  />
                  <span>{item.label}</span>
                </div>
              ))}
            </div>

            <div className="flex justify-end">
              <button
                type="submit"
                disabled={pwSaving}
                className="inline-flex items-center gap-2 rounded-xl bg-amber-500 px-5 py-2.5 text-xs font-extrabold text-slate-950 hover:bg-amber-400 disabled:opacity-50"
              >
                {pwSaving && <Loader2 className="size-3.5 animate-spin" />}
                Đổi mật khẩu & Đăng xuất
              </button>
            </div>
          </form>
        </section>

        {/* Card 3: Logout */}
        <section className="flex flex-col justify-between gap-4 rounded-2xl border border-rose-500/20 bg-rose-500/[.05] p-6 sm:flex-row sm:items-center">
          <div>
            <h2 className="text-sm font-bold text-white">Đăng xuất khỏi tài khoản</h2>
            <p className="mt-1 text-xs text-slate-400">
              Kết thúc phiên đăng nhập hiện tại trên trình duyệt này.
            </p>
          </div>
          <button
            type="button"
            onClick={handleLogout}
            className="inline-flex shrink-0 items-center justify-center gap-2 rounded-xl border border-rose-500/40 bg-rose-600 px-5 py-2.5 text-xs font-bold text-white hover:bg-rose-500"
          >
            <LogOut className="size-4" /> Đăng xuất
          </button>
        </section>
      </div>
    </main>
  );
}
