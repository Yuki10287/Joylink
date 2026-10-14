package com.joylink.order.cart.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import com.joylink.account.auth.model.AccountRole;
import com.joylink.order.cart.dto.CartResponse;
import com.joylink.order.cart.exception.GameNotRentableException;
import com.joylink.order.cart.service.RentalCartService;
import java.math.BigDecimal;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@org.springframework.context.annotation.Import(com.joylink.shared.security.CurrentUser.class)
@WebMvcTest({RentalCartController.class, RentalCartExceptionHandler.class})
// AI 辅助：会话、请求校验和状态码测试经 Codex 协助整理，响应边界由项目使用者复核。
class RentalCartControllerTest {

    @MockitoBean
    private com.joylink.account.auth.service.AuthService authService;

    @org.junit.jupiter.api.BeforeEach
    void activeAccount() {
        when(authService.findActiveUser(7L)).thenReturn(java.util.Optional.of(
                new com.joylink.account.auth.dto.AuthUserResponse(7L, "alice@example.com", "Alice", AccountRole.CUSTOMER)));
    }

    @Test
    void disabledAccountInvalidatesExistingSession() throws Exception {
        when(authService.findActiveUser(7L)).thenReturn(java.util.Optional.empty());
        var session = new org.springframework.mock.web.MockHttpSession();
        session.setAttribute(com.joylink.shared.security.SessionKeys.USER_ID, 7L);
        mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get("/api/cart").session(session))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("AUTHENTICATION_REQUIRED"));
        org.assertj.core.api.Assertions.assertThat(session.isInvalid()).isTrue();
        org.mockito.Mockito.verifyNoInteractions(service);
    }

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private RentalCartService service;

    @Test
    void cartRequiresLoggedInSession() throws Exception {
        mockMvc.perform(get("/api/cart"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("AUTHENTICATION_REQUIRED"));
    }

    @Test
    void getCartUsesTheSessionUserId() throws Exception {
        when(service.getCart(7L)).thenReturn(emptyCart());

        mockMvc.perform(get("/api/cart").sessionAttr(com.joylink.shared.security.SessionKeys.USER_ID, 7L))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.rentalDays").value(3))
                .andExpect(jsonPath("$.items").isEmpty())
                .andExpect(jsonPath("$.payableAmount").value(0.00));

        verify(service).getCart(7L);
    }

    @Test
    void updateCartPassesRentalDaysAndSessionUser() throws Exception {
        when(service.updateRentalDays(7L, 14)).thenReturn(emptyCart());

        mockMvc.perform(put("/api/cart")
                        .sessionAttr(com.joylink.shared.security.SessionKeys.USER_ID, 7L)
                        .contentType("application/json")
                        .content("{\"rentalDays\":14}"))
                .andExpect(status().isOk());

        verify(service).updateRentalDays(7L, 14);
    }

    @Test
    void malformedUpdateReturnsBadRequest() throws Exception {
        mockMvc.perform(put("/api/cart")
                        .sessionAttr(com.joylink.shared.security.SessionKeys.USER_ID, 7L)
                        .contentType("application/json")
                        .content("{\"rentalDays\":null}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_CART_REQUEST"));
    }

    @Test
    void addItemReturnsCreatedCart() throws Exception {
        when(service.addItem(7L, 101L)).thenReturn(emptyCart());

        mockMvc.perform(post("/api/cart/items")
                        .sessionAttr(com.joylink.shared.security.SessionKeys.USER_ID, 7L)
                        .contentType("application/json")
                        .content("{\"gameId\":101}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.rentalDays").value(3));

        verify(service).addItem(7L, 101L);
    }

    @Test
    void unavailableGameMapsToConflict() throws Exception {
        when(service.addItem(7L, 999L)).thenThrow(new GameNotRentableException());

        mockMvc.perform(post("/api/cart/items")
                        .sessionAttr(com.joylink.shared.security.SessionKeys.USER_ID, 7L)
                        .contentType("application/json")
                        .content("{\"gameId\":999}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("GAME_NOT_RENTABLE"));
    }

    @Test
    void deleteItemUsesSessionUserAndGameId() throws Exception {
        when(service.removeItem(7L, 101L)).thenReturn(emptyCart());

        mockMvc.perform(delete("/api/cart/items/101")
                        .sessionAttr(com.joylink.shared.security.SessionKeys.USER_ID, 7L))
                .andExpect(status().isOk());

        verify(service).removeItem(7L, 101L);
    }

    private CartResponse emptyCart() {
        return new CartResponse(3, List.of(), new BigDecimal("0.00"),
                new BigDecimal("0.00"), new BigDecimal("0.00"));
    }
}
