package com.joylink.account.address.service.impl;

import com.joylink.account.address.dto.AddressRequest;
import com.joylink.account.address.dto.AddressResponse;
import com.joylink.account.address.exception.AddressNotFoundException;
import com.joylink.account.address.mapper.UserAddressMapper;
import com.joylink.account.address.model.UserAddress;
import com.joylink.account.address.service.UserAddressService;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** 当前登录顾客的收货地址服务。 */
@Service
public class UserAddressServiceImpl implements UserAddressService {

    private final UserAddressMapper mapper;

    public UserAddressServiceImpl(UserAddressMapper mapper) {
        this.mapper = mapper;
    }

    @Transactional(readOnly = true)
    public List<AddressResponse> list(long userId) {
        requirePositiveUserId(userId);
        List<UserAddress> rows = mapper.findByUserId(userId);
        if (rows == null) {
            return List.of();
        }
        return rows.stream().map(this::toResponse).toList();
    }

    @Transactional
    public AddressResponse create(long userId, AddressRequest request) {
        requirePositiveUserId(userId);
        lockUserRow(userId);

        UserAddress address = fromRequest(userId, request);
        if (address.getIsDefault()) {
            mapper.clearDefaultByUserId(userId);
        }
        mapper.insert(address);
        return toResponse(address);
    }

    @Transactional
    public AddressResponse update(long userId, long addressId, AddressRequest request) {
        requirePositiveUserId(userId);
        requirePositiveAddressId(addressId);
        lockUserRow(userId);

        UserAddress address = mapper.findByIdAndUserId(addressId, userId);
        if (address == null) {
            throw new AddressNotFoundException();
        }
        applyRequest(address, request);
        if (address.getIsDefault()) {
            mapper.clearDefaultByUserId(userId);
        }
        mapper.update(address);
        return toResponse(address);
    }

    @Transactional
    public void delete(long userId, long addressId) {
        requirePositiveUserId(userId);
        requirePositiveAddressId(addressId);
        lockUserRow(userId);

        if (mapper.findByIdAndUserId(addressId, userId) == null
                || mapper.deleteByIdAndUserId(addressId, userId) == 0) {
            throw new AddressNotFoundException();
        }
    }

    @Transactional
    public AddressResponse setDefault(long userId, long addressId) {
        requirePositiveUserId(userId);
        requirePositiveAddressId(addressId);
        lockUserRow(userId);

        UserAddress address = mapper.findByIdAndUserId(addressId, userId);
        if (address == null) {
            throw new AddressNotFoundException();
        }
        mapper.clearDefaultByUserId(userId);
        mapper.setDefault(addressId, userId);
        address.setIsDefault(true);
        return toResponse(address);
    }

    private void lockUserRow(long userId) {
        // 业务设计要求先锁 user_account 行，再切换默认地址，避免并发双默认。
        mapper.lockUserRow(userId);
    }

    private UserAddress fromRequest(long userId, AddressRequest request) {
        UserAddress address = new UserAddress();
        address.setUserId(userId);
        applyRequest(address, request);
        return address;
    }

    private void applyRequest(UserAddress address, AddressRequest request) {
        address.setReceiverName(request.receiverName());
        address.setPhone(request.phone());
        address.setProvince(request.province());
        address.setCity(request.city());
        address.setDistrict(request.district());
        address.setDetail(request.detail());
        address.setPostalCode(normalizePostalCode(request.postalCode()));
        address.setIsDefault(request.isDefault());
    }

    private String normalizePostalCode(String postalCode) {
        return postalCode == null || postalCode.isBlank() ? null : postalCode;
    }

    private AddressResponse toResponse(UserAddress address) {
        return new AddressResponse(
                address.getId() == null ? 0L : address.getId(),
                address.getReceiverName(),
                address.getPhone(),
                address.getProvince(),
                address.getCity(),
                address.getDistrict(),
                address.getDetail(),
                address.getPostalCode(),
                Boolean.TRUE.equals(address.getIsDefault()));
    }

    private void requirePositiveUserId(long userId) {
        if (userId <= 0) {
            throw new com.joylink.account.address.exception.AddressUnauthenticatedException();
        }
    }

    private void requirePositiveAddressId(long addressId) {
        if (addressId <= 0) {
            throw new AddressNotFoundException();
        }
    }
}
