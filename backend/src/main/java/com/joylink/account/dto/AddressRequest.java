package com.joylink.account.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class AddressRequest {
    @NotBlank(message = "收件人不能为空")
    @Size(max = 30, message = "收件人不能超过 30 个字符")
    private String recipientName;

    @NotBlank(message = "联系电话不能为空")
    @Pattern(regexp = "[0-9]{11}", message = "联系电话必须为 11 位数字")
    private String phone;

    @NotBlank(message = "完整地址不能为空")
    @Size(max = 200, message = "完整地址不能超过 200 个字符")
    private String addressText;
}
