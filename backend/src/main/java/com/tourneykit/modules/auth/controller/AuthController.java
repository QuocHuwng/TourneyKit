package com.tourneykit.modules.auth.controller;

import com.tourneykit.common.response.ApiResponse;
import com.tourneykit.modules.auth.dto.AuthResponse;
import com.tourneykit.modules.auth.dto.ForgotPasswordRequest;
import com.tourneykit.modules.auth.dto.LoginRequest;
import com.tourneykit.modules.auth.dto.OtpRequestResponse;
import com.tourneykit.modules.auth.dto.ProfileDtos.ChangePasswordRequest;
import com.tourneykit.modules.auth.dto.ProfileDtos.UpdateProfileRequest;
import com.tourneykit.modules.auth.dto.RegisterRequest;
import com.tourneykit.modules.auth.dto.ResetPasswordRequest;
import com.tourneykit.modules.auth.dto.VerifyOtpRequest;
import com.tourneykit.modules.auth.service.AuthService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/api/auth")
@RequiredArgsConstructor
public class AuthController {

    private final AuthService authService;

    @PostMapping("/register/request-otp")
    public ApiResponse<OtpRequestResponse> requestRegisterOtp(@Valid @RequestBody RegisterRequest request) {
        return ApiResponse.ok("Đã gửi mã OTP xác thực đến email của bạn",
                authService.requestRegisterOtp(request));
    }

    @PostMapping("/register/verify-otp")
    @ResponseStatus(HttpStatus.CREATED)
    public ApiResponse<AuthResponse> verifyRegisterOtp(@Valid @RequestBody VerifyOtpRequest request) {
        return ApiResponse.ok("Xác thực email & đăng ký thành công",
                authService.verifyRegisterOtp(request));
    }

    @PostMapping("/register")
    @ResponseStatus(HttpStatus.CREATED)
    public ApiResponse<AuthResponse> register(@Valid @RequestBody RegisterRequest request) {
        return ApiResponse.ok("Đăng ký thành công", authService.register(request));
    }

    @PostMapping("/login")
    public ApiResponse<AuthResponse> login(@Valid @RequestBody LoginRequest request) {
        return ApiResponse.ok("Đăng nhập thành công", authService.login(request));
    }

    @PostMapping("/forgot-password/request-otp")
    public ApiResponse<OtpRequestResponse> requestForgotPasswordOtp(
            @Valid @RequestBody ForgotPasswordRequest request) {
        return ApiResponse.ok("Đã gửi mã OTP đặt lại mật khẩu đến email của bạn",
                authService.requestForgotPasswordOtp(request));
    }

    @PostMapping("/forgot-password/reset")
    public ApiResponse<Void> resetPassword(@Valid @RequestBody ResetPasswordRequest request) {
        authService.resetPasswordWithOtp(request);
        return ApiResponse.ok("Đặt lại mật khẩu thành công. Bạn có thể đăng nhập bằng mật khẩu mới.", null);
    }

    @GetMapping("/me")
    public ApiResponse<AuthResponse.UserSummaryDto> me(Authentication authentication) {
        return ApiResponse.ok(authService.me(authentication.getName()));
    }

    @PatchMapping("/me")
    public ApiResponse<AuthResponse.UserSummaryDto> updateProfile(
            @Valid @RequestBody UpdateProfileRequest request,
            Authentication authentication) {
        return ApiResponse.ok(
                "Cập nhật thông tin cá nhân thành công",
                authService.updateProfile(authentication.getName(), request));
    }

    @PostMapping(value = "/me/avatar", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ApiResponse<AuthResponse.UserSummaryDto> uploadAvatar(
            @RequestParam("file") MultipartFile file,
            Authentication authentication) {
        return ApiResponse.ok(
                "Cập nhật ảnh đại diện thành công",
                authService.uploadAvatar(authentication.getName(), file));
    }

    @PostMapping("/change-password")
    public ApiResponse<Void> changePassword(
            @Valid @RequestBody ChangePasswordRequest request,
            Authentication authentication) {
        authService.changePassword(authentication.getName(), request);
        return ApiResponse.ok("Đổi mật khẩu thành công. Vui lòng đăng nhập lại bằng mật khẩu mới.", null);
    }
}
