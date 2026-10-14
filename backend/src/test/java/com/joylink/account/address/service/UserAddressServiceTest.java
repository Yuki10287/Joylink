package com.joylink.account.address.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import com.joylink.account.address.dto.AddressRequest;
import com.joylink.account.address.exception.AddressNotFoundException;
import com.joylink.account.address.mapper.UserAddressMapper;
import com.joylink.account.address.model.UserAddress;
import com.joylink.account.address.service.impl.UserAddressServiceImpl;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
// AI 辅助：地址隔离、默认切换和删除边界测试经 Codex 协助整理，规则按 schema 复核。
class UserAddressServiceTest {

    @Mock
    private UserAddressMapper mapper;

    @Test
    void listsOnlyMappedAddressesForTheCurrentUser() {
        UserAddress address = address(8L, 7L, true);
        when(mapper.findByUserId(7L)).thenReturn(List.of(address));

        var response = new UserAddressServiceImpl(mapper).list(7L);

        assertThat(response).hasSize(1);
        assertThat(response.get(0).id()).isEqualTo(8L);
        assertThat(response.get(0).isDefault()).isTrue();
        verify(mapper).findByUserId(7L);
    }

    @Test
    void creatingDefaultAddressClearsExistingDefaultBeforeInsert() {
        AddressRequest request = request(true);
        UserAddress created = new UserAddress();
        created.setId(12L);
        when(mapper.insert(any(UserAddress.class))).thenAnswer(invocation -> {
            UserAddress value = invocation.getArgument(0);
            value.setId(12L);
            return 1;
        });

        var response = new UserAddressServiceImpl(mapper).create(7L, request);

        InOrder order = inOrder(mapper);
        order.verify(mapper).lockUserRow(7L);
        order.verify(mapper).clearDefaultByUserId(7L);
        order.verify(mapper).insert(any(UserAddress.class));
        assertThat(response.id()).isEqualTo(12L);
        assertThat(response.isDefault()).isTrue();
        assertThat(response.postalCode()).isNull();
    }

    @Test
    void setDefaultLocksOwnerThenSwitchesDefaultsInOneServiceCall() {
        UserAddress address = address(8L, 7L, false);
        when(mapper.findByIdAndUserId(8L, 7L)).thenReturn(address);
        when(mapper.setDefault(8L, 7L)).thenReturn(1);

        var response = new UserAddressServiceImpl(mapper).setDefault(7L, 8L);

        InOrder order = inOrder(mapper);
        order.verify(mapper).lockUserRow(7L);
        order.verify(mapper).findByIdAndUserId(8L, 7L);
        order.verify(mapper).clearDefaultByUserId(7L);
        order.verify(mapper).setDefault(8L, 7L);
        assertThat(response.isDefault()).isTrue();
    }

    @Test
    void updateCannotTouchAnotherUsersAddress() {
        when(mapper.findByIdAndUserId(8L, 7L)).thenReturn(null);

        assertThatThrownBy(() -> new UserAddressServiceImpl(mapper).update(7L, 8L, request(false)))
                .isInstanceOf(AddressNotFoundException.class);
    }

    @Test
    void deletingMissingAddressReturnsNotFound() {
        when(mapper.findByIdAndUserId(8L, 7L)).thenReturn(null);

        assertThatThrownBy(() -> new UserAddressServiceImpl(mapper).delete(7L, 8L))
                .isInstanceOf(AddressNotFoundException.class);
    }

    private AddressRequest request(boolean isDefault) {
        return new AddressRequest("小 Joy", "13800138000", "广东省", "广州市",
                "番禺区", "大学城一路 1 号", "", isDefault);
    }

    private UserAddress address(long id, long userId, boolean isDefault) {
        UserAddress address = new UserAddress();
        address.setId(id);
        address.setUserId(userId);
        address.setReceiverName("小 Joy");
        address.setPhone("13800138000");
        address.setProvince("广东省");
        address.setCity("广州市");
        address.setDistrict("番禺区");
        address.setDetail("大学城一路 1 号");
        address.setIsDefault(isDefault);
        return address;
    }
}
