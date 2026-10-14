package com.joylink.order.cart.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import com.joylink.order.cart.exception.CartItemAlreadyExistsException;
import com.joylink.order.cart.exception.CartItemNotFoundException;
import com.joylink.order.cart.exception.GameNotRentableException;
import com.joylink.order.cart.exception.InvalidRentalDaysException;
import com.joylink.order.cart.mapper.RentalCartMapper;
import com.joylink.order.cart.mapper.model.RentableGameRow;
import com.joylink.order.cart.mapper.model.RentalCartRow;
import com.joylink.order.cart.model.RentalCart;
import com.joylink.order.cart.service.impl.RentalCartServiceImpl;
import java.math.BigDecimal;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
// AI 辅助：租赁车业务边界测试经 Codex 协助整理，金额和状态断言按项目约定复核。
class RentalCartServiceTest {

    @Mock
    private RentalCartMapper mapper;

    @Test
    void missingCartIsRepresentedAsAnEmptyDefaultCart() {
        when(mapper.findCartByUserId(7L)).thenReturn(null);

        var response = new RentalCartServiceImpl(mapper).getCart(7L);

        assertThat(response.rentalDays()).isEqualTo(3);
        assertThat(response.items()).isEmpty();
        assertThat(response.payableAmount()).isEqualByComparingTo("0.00");
    }

    @Test
    void computesRentAndDepositWithoutDependingOnStock() {
        RentalCart cart = cart(11L, 7L, 7);
        RentalCartRow row = row(21L, 101L, "星海远征", "12.00", "80.00", 2, 0);
        when(mapper.findCartByUserId(7L)).thenReturn(cart);
        when(mapper.findCartItems(7L)).thenReturn(List.of(row));

        var response = new RentalCartServiceImpl(mapper).getCart(7L);

        assertThat(response.items()).hasSize(1);
        assertThat(response.items().get(0).availableQuantity()).isZero();
        assertThat(response.rentAmount()).isEqualByComparingTo("84.00");
        assertThat(response.depositAmount()).isEqualByComparingTo("80.00");
        assertThat(response.payableAmount()).isEqualByComparingTo("164.00");
    }

    @Test
    void addItemAllowsAnOnShelfGameWithZeroAvailableStock() {
        RentalCart cart = cart(11L, 7L, 3);
        when(mapper.findRentableGameById(101L)).thenReturn(rentable(101L));
        when(mapper.findCartByUserId(7L)).thenReturn(cart);
        when(mapper.countCartItem(11L, 101L)).thenReturn(0);
        when(mapper.findCartItems(7L)).thenReturn(List.of());

        var response = new RentalCartServiceImpl(mapper).addItem(7L, 101L);

        verify(mapper).insertCartItem(11L, 101L);
        assertThat(response.items()).isEmpty();
    }

    @Test
    void rejectsUnsupportedRentalDays() {
        assertThatThrownBy(() -> new RentalCartServiceImpl(mapper).updateRentalDays(7L, 5))
                .isInstanceOf(InvalidRentalDaysException.class);
    }

    @Test
    void rejectsUnavailableGameBeforeCreatingCart() {
        when(mapper.findRentableGameById(999L)).thenReturn(null);

        assertThatThrownBy(() -> new RentalCartServiceImpl(mapper).addItem(7L, 999L))
                .isInstanceOf(GameNotRentableException.class);
    }

    @Test
    void rejectsDuplicateItemForTheSameUser() {
        RentalCart cart = cart(11L, 7L, 3);
        when(mapper.findRentableGameById(101L)).thenReturn(rentable(101L));
        when(mapper.findCartByUserId(7L)).thenReturn(cart);
        when(mapper.countCartItem(11L, 101L)).thenReturn(1);

        assertThatThrownBy(() -> new RentalCartServiceImpl(mapper).addItem(7L, 101L))
                .isInstanceOf(CartItemAlreadyExistsException.class);
    }

    @Test
    void removingMissingItemReturnsNotFound() {
        RentalCart cart = cart(11L, 7L, 3);
        when(mapper.findCartByUserId(7L)).thenReturn(cart);
        when(mapper.deleteCartItem(11L, 101L)).thenReturn(0);

        assertThatThrownBy(() -> new RentalCartServiceImpl(mapper).removeItem(7L, 101L))
                .isInstanceOf(CartItemNotFoundException.class);
    }

    private RentalCart cart(long id, long userId, int rentalDays) {
        RentalCart cart = new RentalCart();
        cart.setId(id);
        cart.setUserId(userId);
        cart.setRentalDays(rentalDays);
        return cart;
    }

    private RentableGameRow rentable(long gameId) {
        RentableGameRow row = new RentableGameRow();
        row.setGameId(gameId);
        return row;
    }

    private RentalCartRow row(long itemId, long gameId, String name, String dailyRent,
            String deposit, int total, int available) {
        RentalCartRow row = new RentalCartRow();
        row.setItemId(itemId);
        row.setGameId(gameId);
        row.setGameName(name);
        row.setDailyRent(new BigDecimal(dailyRent));
        row.setDeposit(new BigDecimal(deposit));
        row.setTotalQuantity(total);
        row.setAvailableQuantity(available);
        return row;
    }
}
