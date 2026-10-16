package com.joylink.account.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class ChangePasswordRequest {
    @NotBlank(message = "当前密码不能为空")
    private String currentPassword;

    @NotNull(message = "新密码不能为空")
    @Pattern(regexp = "^[\\x21-\\x7E]{8,32}$", message = "新密码须为 8～32 位字母、数字或常见符号")
    private String newPassword;
}
