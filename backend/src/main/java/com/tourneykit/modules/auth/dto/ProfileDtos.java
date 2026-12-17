package com.tourneykit.modules.auth.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public final class ProfileDtos {

    private ProfileDtos() {}

    public record UpdateProfileRequest(
            @NotBlank(message = "Họ tên không được để trống")
            @Size(min = 2, max = 150, message = "Họ tên phải từ 2 đến 150 ký tự")
            String fullName,
            @Size(max = 500, message = "Đường dẫn ảnh đại diện tối đa 500 ký tự")
            String avatarUrl
    ) {}

    public record ChangePasswordRequest(
            @NotBlank(message = "Vui lòng nhập mật khẩu hiện tại")
            String currentPassword,
            @NotBlank(message = "Mật khẩu mới không được để trống")
            @Size(min = 8, max = 100, message = "Mật khẩu mới phải từ 8 đến 100 ký tự")
            @Pattern(
                    regexp = "^(?=.*[a-z])(?=.*[A-Z])(?=.*\\d).+$",
                    message = "Mật khẩu mới phải gồm ít nhất 1 chữ hoa, 1 chữ thường và 1 chữ số"
            )
            String newPassword
    ) {}
}
