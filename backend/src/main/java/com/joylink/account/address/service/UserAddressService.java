package com.joylink.account.address.service;

import com.joylink.account.address.dto.AddressRequest;
import com.joylink.account.address.dto.AddressResponse;
import java.util.List;

/** Public business contract. */
public interface UserAddressService {
    List<AddressResponse> list(long userId);
    AddressResponse create(long userId, AddressRequest request);
    AddressResponse update(long userId, long addressId, AddressRequest request);
    void delete(long userId, long addressId);
    AddressResponse setDefault(long userId, long addressId);
}
