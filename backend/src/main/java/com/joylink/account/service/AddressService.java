package com.joylink.account.service;

import com.joylink.account.dto.AddressRequest;
import com.joylink.account.dto.AddressView;
import jakarta.validation.Valid;
import java.util.List;

public interface AddressService {
    List<AddressView> list(long customerId);

    AddressView get(long customerId, long addressId);

    /** 调用方已共享锁定账户；地址快照与建单使用同一事务。 */
    AddressView getForCheckout(long customerId, long addressId);

    AddressView create(long customerId, long authVersion, @Valid AddressRequest request);

    AddressView update(long customerId, long authVersion, long addressId, @Valid AddressRequest request);

    AddressView setDefault(long customerId, long authVersion, long addressId);

    void delete(long customerId, long authVersion, long addressId);
}
