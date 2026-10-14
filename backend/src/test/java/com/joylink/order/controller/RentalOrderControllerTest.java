package com.joylink.order.controller;

import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import com.joylink.account.auth.model.AccountRole;
import com.joylink.order.dto.OrderResponse;
import com.joylink.order.exception.EmptyCartException;
import com.joylink.order.model.OrderStatus;
import com.joylink.order.service.RentalOrderService;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@org.springframework.context.annotation.Import(com.joylink.shared.security.CurrentUser.class)
@WebMvcTest({RentalOrderController.class, RentalOrderExceptionHandler.class})
class RentalOrderControllerTest {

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
        mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get("/api/orders").session(session))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("AUTHENTICATION_REQUIRED"));
        org.assertj.core.api.Assertions.assertThat(session.isInvalid()).isTrue();
        org.mockito.Mockito.verifyNoInteractions(service);
    }

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private RentalOrderService service;

    @Test
    void orderRequiresLoggedInSession() throws Exception {
        mockMvc.perform(get("/api/orders"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("AUTHENTICATION_REQUIRED"));
    }

    @Test
    void createUsesSessionUserAndAddressId() throws Exception {
        when(service.create(7L, 8L)).thenReturn(response());

        mockMvc.perform(post("/api/orders")
                        .sessionAttr(com.joylink.shared.security.SessionKeys.USER_ID, 7L)
                        .contentType("application/json")
                        .content("{\"addressId\":8}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("PENDING_PAYMENT"));

        verify(service).create(7L, 8L);
    }

    @Test
    void missingAddressIdReturnsBadRequest() throws Exception {
        mockMvc.perform(post("/api/orders")
                        .sessionAttr(com.joylink.shared.security.SessionKeys.USER_ID, 7L)
                        .contentType("application/json")
                        .content("{}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_ORDER_REQUEST"));
    }

    @Test
    void emptyCartMapsToConflict() throws Exception {
        when(service.create(7L, 8L)).thenThrow(new EmptyCartException());

        mockMvc.perform(post("/api/orders")
                        .sessionAttr(com.joylink.shared.security.SessionKeys.USER_ID, 7L)
                        .contentType("application/json")
                        .content("{\"addressId\":8}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("EMPTY_CART"));
    }

    @Test
    void listAndDetailUseSessionUser() throws Exception {
        when(service.list(7L, 1, 10)).thenReturn(new com.joylink.order.dto.OrderPage(List.of(
                new com.joylink.order.dto.OrderSummary(900L, "JLTEST001", OrderStatus.PENDING_PAYMENT, 3,
                        new BigDecimal("116.00"), null)), 1, 1, 10));
        when(service.getById(7L, 900L)).thenReturn(response());

        mockMvc.perform(get("/api/orders")
                        .sessionAttr(com.joylink.shared.security.SessionKeys.USER_ID, 7L))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].id").value(900));
        mockMvc.perform(get("/api/orders/900")
                        .sessionAttr(com.joylink.shared.security.SessionKeys.USER_ID, 7L))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.orderNo").value("JLTEST001"));

        verify(service).list(7L, 1, 10);
        verify(service).getById(7L, 900L);
    }

    @Test
    void receiptUsesSessionIdentityAndIgnoresClientClock() throws Exception {
        when(service.confirmReceipt(7L, 900L)).thenReturn(response());
        mockMvc.perform(post("/api/orders/900/receipt").sessionAttr(com.joylink.shared.security.SessionKeys.USER_ID, 7L)
                        .contentType("application/json").content("{\"userId\":99,\"rentalDays\":999,\"receivedAt\":\"2099-01-01\"}"))
                .andExpect(status().isOk());
        verify(service).confirmReceipt(7L, 900L);
    }

    @Test
    void receiptRejectsGuestAndDisabledSession() throws Exception {
        mockMvc.perform(post("/api/orders/900/receipt")).andExpect(status().isUnauthorized());
        when(authService.findActiveUser(7L)).thenReturn(java.util.Optional.empty());
        mockMvc.perform(post("/api/orders/900/receipt").sessionAttr(com.joylink.shared.security.SessionKeys.USER_ID, 7L))
                .andExpect(status().isUnauthorized());
        org.mockito.Mockito.verifyNoInteractions(service);
    }

    @Test
    void receiptMapsOwnershipAndStateErrors() throws Exception {
        when(service.confirmReceipt(7L,900L)).thenThrow(new com.joylink.order.exception.OrderNotFoundException());
        mockMvc.perform(post("/api/orders/900/receipt").sessionAttr(com.joylink.shared.security.SessionKeys.USER_ID, 7L))
                .andExpect(status().isNotFound()).andExpect(jsonPath("$.code").value("ORDER_NOT_FOUND"));
        org.mockito.Mockito.doThrow(new com.joylink.order.exception.ReceiptStateException())
                .when(service).confirmReceipt(7L,900L);
        mockMvc.perform(post("/api/orders/900/receipt").sessionAttr(com.joylink.shared.security.SessionKeys.USER_ID, 7L))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("RECEIPT_STATE_CONFLICT"));
    }

    @Test
    void receiptRejectsInvalidOrderId() throws Exception {
        mockMvc.perform(post("/api/orders/invalid/receipt").sessionAttr(com.joylink.shared.security.SessionKeys.USER_ID, 7L))
                .andExpect(status().isBadRequest());
        org.mockito.Mockito.verifyNoInteractions(service);
    }

    private OrderResponse response() {
        return new OrderResponse(900L, "JLTEST001", OrderStatus.PENDING_PAYMENT, 3,
                new BigDecimal("36.00"), new BigDecimal("80.00"), new BigDecimal("116.00"),
                LocalDateTime.of(2026, 9, 30, 20, 0), null, List.of(), List.of(), null, null, null);
    }
}
