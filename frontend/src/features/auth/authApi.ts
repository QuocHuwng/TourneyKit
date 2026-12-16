import { axiosClient } from "@/api/axiosClient";

export interface OtpRequestResponse {
  email: string;
  expiresInSeconds: number;
  resendCooldownSeconds: number;
  sentViaSmtp: boolean;
  devOtpPreview?: string;
}

export interface AuthApiResponse {
  accessToken: string;
  user: {
    id: number;
    fullName: string;
    email: string;
    systemRole: string;
  };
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
