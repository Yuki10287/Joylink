package com.joylink.account.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class LoginRequest {
    @NotBlank(message = "用户名不能为空")
    @Pattern(regexp = "^[A-Za-z0-9_]{3,30}$", message = "用户名须为 3～30 位字母、数字或下划线")
    private String username;

    @NotBlank(message = "密码不能为空")
    private String password;
}
