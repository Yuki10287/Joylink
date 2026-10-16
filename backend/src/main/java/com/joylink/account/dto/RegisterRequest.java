package com.joylink.account.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class RegisterRequest {
    @NotBlank(message = "用户名不能为空")
    @Pattern(regexp = "^[A-Za-z0-9_]{3,30}$", message = "用户名须为 3～30 位字母、数字或下划线")
    private String username;

    @NotNull(message = "密码不能为空")
    @Pattern(regexp = "^[\\x21-\\x7E]{8,32}$", message = "密码须为 8～32 位字母、数字或常见符号")
    private String password;

    @Size(max = 30, message = "昵称不能超过 30 个字符")
    private String nickname;

    @NotBlank(message = "邮箱不能为空")
    @Email(message = "邮箱格式不正确")
    private String email;
}
