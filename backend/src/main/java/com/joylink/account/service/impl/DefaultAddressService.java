package com.joylink.account.service.impl;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.joylink.account.dto.AddressRequest;
import com.joylink.account.dto.AddressView;
import com.joylink.account.entity.Account;
import com.joylink.account.entity.Address;
import com.joylink.account.mapper.AccountMapper;
import com.joylink.account.mapper.AddressMapper;
import com.joylink.account.service.AddressService;
import com.joylink.shared.audit.OperationLogEntry;
import com.joylink.shared.audit.OperationLogService;
import com.joylink.shared.audit.enums.ActorKind;
import com.joylink.shared.audit.enums.EntityType;
import com.joylink.shared.audit.enums.OperationAction;
import com.joylink.shared.audit.enums.OperationResult;
import com.joylink.shared.audit.enums.OperationSource;
import com.joylink.shared.error.BusinessException;
import com.joylink.shared.error.ErrorCode;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;

@Service
@Validated
@PreAuthorize("hasRole('CUSTOMER')")
@RequiredArgsConstructor
public class DefaultAddressService implements AddressService {
    private final AddressMapper addresses;
    private final AccountMapper accounts;
    private final OperationLogService operationLog;
    private final Clock clock;

    @Override
    public List<AddressView> list(long customerId) {
        return addresses.selectList(Wrappers.<Address>lambdaQuery()
                        .eq(Address::getCustomerId, customerId).orderByAsc(Address::getId))
                .stream().map(AddressView::from).toList();
    }

    @Override
    public AddressView get(long customerId, long addressId) {
        return AddressView.from(findOwnedAddress(customerId, addressId, false));
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public AddressView getForCheckout(long customerId, long addressId) {
        var address = addresses.selectOne(Wrappers.<Address>lambdaQuery()
                .eq(Address::getId, addressId).eq(Address::getCustomerId, customerId).last("FOR SHARE"));
        if (address == null) throw new BusinessException(ErrorCode.RESOURCE_NOT_FOUND);
        return AddressView.from(address);
    }

    @Override
    @Transactional
    public AddressView create(long customerId, long authVersion, AddressRequest request) {
        lockCurrentAccount(customerId, authVersion);
        var address = new Address();
        address.setCustomerId(customerId);
        copyFields(request, address);
        if (Boolean.TRUE.equals(request.getIsDefault())) clearDefault(customerId);
        addresses.insert(address);
        record(customerId, address.getId(), OperationAction.ADDRESS_CREATED);
        return AddressView.from(address);
    }

    @Override
    @Transactional
    public AddressView update(long customerId, long authVersion, long addressId, AddressRequest request) {
        lockCurrentAccount(customerId, authVersion);
        var address = findOwnedAddress(customerId, addressId, true);
        copyFields(request, address);
        if (Boolean.TRUE.equals(request.getIsDefault())) clearDefault(customerId);
        addresses.updateById(address);
        record(customerId, addressId, OperationAction.ADDRESS_UPDATED);
        return AddressView.from(address);
    }

    @Override
    @Transactional
    public AddressView setDefault(long customerId, long authVersion, long addressId) {
        lockCurrentAccount(customerId, authVersion);
        var address = findOwnedAddress(customerId, addressId, true);
        if (!address.getIsDefault()) {
            clearDefault(customerId);
            address.setIsDefault(true);
            addresses.updateById(address);
            record(customerId, addressId, OperationAction.ADDRESS_UPDATED);
        }
        return AddressView.from(address);
    }

    private void clearDefault(long customerId) {
        // 同一顾客的写入已由账户行锁串行化；先清除旧标记再设置新标记。
        addresses.update(Wrappers.<Address>lambdaUpdate().eq(Address::getCustomerId, customerId)
                .eq(Address::getIsDefault, true).set(Address::getIsDefault, false));
    }

    @Override
    @Transactional
    public void delete(long customerId, long authVersion, long addressId) {
        lockCurrentAccount(customerId, authVersion);
        findOwnedAddress(customerId, addressId, true);
        addresses.deleteById(addressId);
        record(customerId, addressId, OperationAction.ADDRESS_DELETED);
    }

    private void lockCurrentAccount(long customerId, long authVersion) {
        // 账户先于地址加锁；等待改密提交的旧会话不得继续写入。
        var account = accounts.selectOne(Wrappers.<Account>lambdaQuery()
                .select(Account::getAuthVersion).eq(Account::getId, customerId).last("FOR UPDATE"));
        if (account == null || account.getAuthVersion() != authVersion) {
            throw new BusinessException(ErrorCode.AUTHENTICATION_REQUIRED);
        }
    }

    private Address findOwnedAddress(long customerId, long addressId, boolean forUpdate) {
        var query = Wrappers.<Address>lambdaQuery()
                .eq(Address::getId, addressId).eq(Address::getCustomerId, customerId);
        if (forUpdate) query.last("FOR UPDATE");
        var address = addresses.selectOne(query);
        if (address == null) throw new BusinessException(ErrorCode.RESOURCE_NOT_FOUND);
        return address;
    }

    private void copyFields(AddressRequest request, Address address) {
        address.setRecipientName(request.getRecipientName());
        address.setPhone(request.getPhone());
        address.setAddressText(request.getAddressText());
        if (request.getIsDefault() != null) address.setIsDefault(request.getIsDefault());
    }

    private void record(long customerId, long addressId, OperationAction action) {
        operationLog.append(new OperationLogEntry(ActorKind.CUSTOMER, customerId, OperationSource.REQUEST,
                action, EntityType.ADDRESS, addressId, OperationResult.SUCCESS, null, LocalDateTime.now(clock)));
    }
}
