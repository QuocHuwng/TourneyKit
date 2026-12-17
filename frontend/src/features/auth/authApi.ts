import { axiosClient } from "@/api/axiosClient";

export interface OtpRequestResponse {
  email: string;
  expiresInSeconds: number;
  resendCooldownSeconds: number;
  sentViaSmtp: boolean;
  devOtpPreview?: string;
}

export interface UserSummaryDto {
  id: number;
  fullName: string;
  email: string;
  systemRole: string;
  avatarUrl?: string | null;
}

export interface AuthApiResponse {
  accessToken: string;
  user: UserSummaryDto;
}

interface ApiEnvelope<T> {
  success: boolean;
  code: string;
  message: string;
  data: T;
}

export async function requestRegisterOtpApi(payload: {
  fullName: string;
  email: string;
  password: string;
}): Promise<OtpRequestResponse> {
  const { data } = await axiosClient.post<ApiEnvelope<OtpRequestResponse>>(
    "/auth/register/request-otp",
    payload
  );
  return data.data;
}

export async function verifyRegisterOtpApi(payload: {
  email: string;
  otpCode: string;
}): Promise<AuthApiResponse> {
  const { data } = await axiosClient.post<ApiEnvelope<AuthApiResponse>>(
    "/auth/register/verify-otp",
    payload
  );
  return data.data;
}

export async function loginApi(payload: {
  email: string;
  password: string;
}): Promise<AuthApiResponse> {
  const { data } = await axiosClient.post<ApiEnvelope<AuthApiResponse>>(
    "/auth/login",
    payload
  );
  return data.data;
}

export async function requestForgotPasswordOtpApi(email: string): Promise<OtpRequestResponse> {
  const { data } = await axiosClient.post<ApiEnvelope<OtpRequestResponse>>(
    "/auth/forgot-password/request-otp",
    { email }
  );
  return data.data;
}

export async function resetPasswordWithOtpApi(payload: {
  email: string;
  otpCode: string;
  newPassword: string;
}): Promise<void> {
  await axiosClient.post<ApiEnvelope<null>>("/auth/forgot-password/reset", payload);
}

export async function getMeApi(): Promise<UserSummaryDto> {
  const { data } = await axiosClient.get<ApiEnvelope<UserSummaryDto>>("/auth/me");
  return data.data;
}

export async function updateProfileApi(payload: {
  fullName: string;
  avatarUrl?: string | null;
}): Promise<UserSummaryDto> {
  const { data } = await axiosClient.patch<ApiEnvelope<UserSummaryDto>>("/auth/me", payload);
  return data.data;
}

export async function uploadAvatarApi(file: File): Promise<UserSummaryDto> {
  const form = new FormData();
  form.append("file", file);
  const { data } = await axiosClient.post<ApiEnvelope<UserSummaryDto>>("/auth/me/avatar", form, {
    headers: { "Content-Type": "multipart/form-data" },
  });
  return data.data;
}

export async function changePasswordApi(payload: {
  currentPassword: string;
  newPassword: string;
}): Promise<void> {
  await axiosClient.post<ApiEnvelope<null>>("/auth/change-password", payload);
}
