package com.joylink.order.mapper.model;

import lombok.Getter;
import lombok.Setter;

/** 收货地址及订单地址快照投影。 */
@Getter
@Setter
public class OrderAddressRow {

    private String receiverName;
    private String phone;
    private String province;
    private String city;
    private String district;
    private String detail;
    private String postalCode;
}
