package com.joylink.order.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import com.joylink.catalog.model.ShelfStatus;
import com.joylink.order.cart.model.RentalCart;
import com.joylink.order.exception.EmptyCartException;
import com.joylink.order.exception.OrderAddressNotFoundException;
import com.joylink.order.exception.OrderGameNotRentableException;
import com.joylink.order.mapper.RentalOrderMapper;
import com.joylink.order.mapper.model.OrderAddressRow;
import com.joylink.order.mapper.model.OrderCreationItemRow;
import com.joylink.order.model.OrderStatus;
import com.joylink.order.model.RentalOrder;
import com.joylink.order.service.impl.RentalOrderServiceImpl;
import java.math.BigDecimal;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DuplicateKeyException;

@ExtendWith(MockitoExtension.class)
class RentalOrderServiceTest {

    @Mock
    private RentalOrderMapper mapper;

    @Mock
    private OrderNumberGenerator numberGenerator;

    @Test
    void listingPreservesItemsAndTotalFromMapperPage() {
        var persistedPage = new com.baomidou.mybatisplus.extension.plugins.pagination.Page<RentalOrder>(2, 10, 11);
        persistedPage.setRecords(List.of(order(900L, "JLTEST001")));
        when(mapper.findOrdersByUserId(7L, 2, 10)).thenReturn(persistedPage);
        var page = new RentalOrderServiceImpl(mapper, numberGenerator).list(7L,2,10);
        assertThat(page.total()).isEqualTo(11L);
        assertThat(page.items()).hasSize(1);
        verify(mapper).findOrdersByUserId(7L, 2, 10);
        org.mockito.Mockito.verifyNoMoreInteractions(mapper);
    }

    @Test
    void invalidPageBoundsFailBeforeDatabaseAccess() {
        var service = new RentalOrderServiceImpl(mapper, numberGenerator);
        for (int[] params : new int[][]{{0,10},{1,0},{1,51}}) {
            assertThatThrownBy(() -> service.list(7L,params[0],params[1]))
                    .isInstanceOf(com.joylink.order.exception.InvalidOrderRequestException.class);
        }
        org.mockito.Mockito.verifyNoInteractions(mapper);
    }

    @Test
    void createsPendingOrderFromCurrentCartAndClearsOnlySnapshottedItems() {
        RentalCart cart = cart(31L, 7L, 7);
        OrderCreationItemRow first = gameRow(101L, 501L, "星海远征", "12.00", "80.00", true);
        OrderCreationItemRow second = gameRow(102L, 502L, "迷你派对", "8.00", "60.00", true);
        OrderAddressRow address = address("小 Joy");
        RentalOrder persisted = order(900L, "JLTEST001");
        when(mapper.findCartByUserIdForUpdate(7L)).thenReturn(cart);
        when(mapper.findCartItemsForOrder(31L, 7L)).thenReturn(List.of(first, second));
        when(mapper.findAddressByIdAndUserId(8L, 7L)).thenReturn(address);
        when(numberGenerator.generate()).thenReturn("JLTEST001");
        when(mapper.findOrderByIdAndUserId(900L, 7L)).thenReturn(persisted);
        when(mapper.findShippingAddressByOrderId(900L)).thenReturn(address);
        when(mapper.findOrderItems(900L)).thenReturn(List.of());
        when(mapper.findOrderStatusHistory(900L)).thenReturn(List.of());
        when(mapper.insert(any(RentalOrder.class))).thenAnswer(invocation -> {
            RentalOrder value = invocation.getArgument(0);
            value.setId(900L);
            value.setCreatedAt(java.time.LocalDateTime.of(2026, 9, 30, 20, 0));
            return 1;
        });

        var response = new RentalOrderServiceImpl(mapper, numberGenerator).create(7L, 8L);

        assertThat(response.id()).isEqualTo(900L);
        ArgumentCaptor<RentalOrder> orderCaptor = ArgumentCaptor.forClass(RentalOrder.class);
        verify(mapper).insert(orderCaptor.capture());
        assertThat(orderCaptor.getValue().getStatus()).isEqualTo(OrderStatus.PENDING_PAYMENT);
        assertThat(orderCaptor.getValue().getRentalDays()).isEqualTo(7);
        assertThat(orderCaptor.getValue().getRentAmount()).isEqualByComparingTo("140.00");
        assertThat(orderCaptor.getValue().getDepositAmount()).isEqualByComparingTo("140.00");
        assertThat(orderCaptor.getValue().getPayableAmount()).isEqualByComparingTo("280.00");
        verify(mapper).deleteCartItemsByIds(List.of(501L, 502L), 31L);
        InOrder order = inOrder(mapper);
        order.verify(mapper).findCartByUserIdForUpdate(7L);
        order.verify(mapper).findCartItemsForOrder(31L, 7L);
        order.verify(mapper).insertShippingAddress(900L, address);
        order.verify(mapper).insertInitialStatusHistory(900L, 7L, "顾客提交订单");
    }

    @Test
    void emptyCartFailsBeforeAddressLookup() {
        when(mapper.findCartByUserIdForUpdate(7L)).thenReturn(null);

        assertThatThrownBy(() -> new RentalOrderServiceImpl(mapper, numberGenerator).create(7L, 8L))
                .isInstanceOf(EmptyCartException.class);
    }

    @Test
    void addressMustBelongToCurrentUser() {
        when(mapper.findCartByUserIdForUpdate(7L)).thenReturn(cart(31L, 7L, 3));
        when(mapper.findCartItemsForOrder(31L, 7L))
                .thenReturn(List.of(gameRow(101L, 501L, "星海远征", "12.00", "80.00", true)));
        when(mapper.findAddressByIdAndUserId(99L, 7L)).thenReturn(null);

        assertThatThrownBy(() -> new RentalOrderServiceImpl(mapper, numberGenerator).create(7L, 99L))
                .isInstanceOf(OrderAddressNotFoundException.class);
    }

    @Test
    void staleGameStateBlocksOrderBeforeAnyWrite() {
        when(mapper.findCartByUserIdForUpdate(7L)).thenReturn(cart(31L, 7L, 3));
        when(mapper.findCartItemsForOrder(31L, 7L))
                .thenReturn(List.of(gameRow(101L, 501L, "已下架", "12.00", "80.00", false)));
        when(mapper.findAddressByIdAndUserId(8L, 7L)).thenReturn(address("小 Joy"));

        assertThatThrownBy(() -> new RentalOrderServiceImpl(mapper, numberGenerator).create(7L, 8L))
                .isInstanceOf(OrderGameNotRentableException.class);
        verify(mapper, org.mockito.Mockito.never()).insert(any(RentalOrder.class));
    }

    @Test
    void duplicateOrderNumberIsRetriedWithAnotherGeneratedValue() {
        when(mapper.findCartByUserIdForUpdate(7L)).thenReturn(cart(31L, 7L, 3));
        when(mapper.findCartItemsForOrder(31L, 7L))
                .thenReturn(List.of(gameRow(101L, 501L, "星海远征", "12.00", "80.00", true)));
        when(mapper.findAddressByIdAndUserId(8L, 7L)).thenReturn(address("小 Joy"));
        when(numberGenerator.generate()).thenReturn("JL_DUPLICATE", "JL_UNIQUE");
        when(mapper.insert(any(RentalOrder.class)))
                .thenThrow(new DuplicateKeyException("duplicate"))
                .thenAnswer(invocation -> {
                    RentalOrder value = invocation.getArgument(0);
                    value.setId(900L);
                    return 1;
                });
        RentalOrder persisted = order(900L, "JL_UNIQUE");
        when(mapper.findOrderByIdAndUserId(900L, 7L)).thenReturn(persisted);
        when(mapper.findShippingAddressByOrderId(900L)).thenReturn(address("小 Joy"));
        when(mapper.findOrderItems(900L)).thenReturn(List.of());
        when(mapper.findOrderStatusHistory(900L)).thenReturn(List.of());

        new RentalOrderServiceImpl(mapper, numberGenerator).create(7L, 8L);

        verify(numberGenerator, org.mockito.Mockito.times(2)).generate();
    }

    private RentalCart cart(long id, long userId, int days) {
        RentalCart value = new RentalCart();
        value.setId(id);
        value.setUserId(userId);
        value.setRentalDays(days);
        return value;
    }

    private OrderCreationItemRow gameRow(long gameId, long itemId, String name, String rent,
            String deposit, boolean rentable) {
        OrderCreationItemRow row = new OrderCreationItemRow();
        row.setGameId(gameId);
        row.setItemId(itemId);
        row.setGameName(name);
        row.setDailyRent(new BigDecimal(rent));
        row.setDeposit(new BigDecimal(deposit));
        row.setShelfStatus(rentable ? ShelfStatus.ON_SHELF : ShelfStatus.OFF_SHELF);
        row.setCategoryEnabled(rentable);
        return row;
    }

    private OrderAddressRow address(String receiver) {
        OrderAddressRow value = new OrderAddressRow();
        value.setReceiverName(receiver);
        value.setPhone("13800138000");
        value.setProvince("广东省");
        value.setCity("广州市");
        value.setDistrict("番禺区");
        value.setDetail("大学城一路 1 号");
        return value;
    }

    private RentalOrder order(long id, String number) {
        RentalOrder value = new RentalOrder();
        value.setId(id);
        value.setOrderNo(number);
        value.setUserId(7L);
        value.setStatus(OrderStatus.PENDING_PAYMENT);
        value.setRentalDays(3);
        value.setRentAmount(new BigDecimal("12.00"));
        value.setDepositAmount(new BigDecimal("80.00"));
        value.setPayableAmount(new BigDecimal("92.00"));
        value.setCreatedAt(java.time.LocalDateTime.of(2026, 9, 30, 20, 0));
        return value;
    }
}
