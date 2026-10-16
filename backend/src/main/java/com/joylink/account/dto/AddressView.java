package com.joylink.account.dto;

import com.fasterxml.jackson.databind.annotation.JsonSerialize;
import com.fasterxml.jackson.databind.ser.std.ToStringSerializer;
import com.joylink.account.entity.Address;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Getter;
import lombok.RequiredArgsConstructor;

@Schema(requiredProperties = {"id", "recipientName", "phone", "addressText", "isDefault"})
@Getter
@RequiredArgsConstructor
public class AddressView {
    @Schema(type = "string", pattern = "^[0-9]+$")
    @JsonSerialize(using = ToStringSerializer.class)
    private final Long id;
    private final String recipientName;
    private final String phone;
    private final String addressText;
    private final Boolean isDefault;

    public static AddressView from(Address address) {
        return new AddressView(address.getId(), address.getRecipientName(), address.getPhone(),
                address.getAddressText(), address.getIsDefault());
    }
}
