package com.joylink.account.address.dto;

import com.fasterxml.jackson.annotation.JsonProperty;

/** 收货地址公开响应，不包含账户或认证字段。 */
public record AddressResponse(
        long id,
        String receiverName,
        String phone,
        String province,
        String city,
        String district,
        String detail,
        String postalCode,
        @JsonProperty("isDefault") boolean isDefault) {
}
