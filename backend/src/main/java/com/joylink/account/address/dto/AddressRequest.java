package com.joylink.account.address.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import com.fasterxml.jackson.annotation.JsonProperty;

/** 收货地址新增和全量修改请求。 */
public record AddressRequest(
        @NotBlank @Size(max = 50) String receiverName,
        @NotBlank @Size(max = 30) String phone,
        @NotBlank @Size(max = 50) String province,
        @NotBlank @Size(max = 50) String city,
        @NotBlank @Size(max = 50) String district,
        @NotBlank @Size(max = 255) String detail,
        @Size(max = 20) String postalCode,
        @JsonProperty("isDefault") boolean isDefault) {
}
