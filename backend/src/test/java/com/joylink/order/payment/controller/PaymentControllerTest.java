package com.joylink.order.payment.controller;

import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import com.joylink.account.auth.model.AccountRole;
import com.joylink.order.model.OrderStatus;
import com.joylink.order.payment.dto.PaymentResponse;
import com.joylink.order.payment.model.PaymentStatus;
import com.joylink.order.payment.service.PaymentResult;
import com.joylink.order.payment.service.PaymentService;
import com.joylink.shared.error.ErrorCode;
import java.math.BigDecimal;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@org.springframework.context.annotation.Import(com.joylink.shared.security.CurrentUser.class)
@WebMvcTest({PaymentController.class, PaymentExceptionHandler.class})
class PaymentControllerTest {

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
        mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get("/api/orders/900/payment/request").session(session))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("AUTHENTICATION_REQUIRED"));
        org.assertj.core.api.Assertions.assertThat(session.isInvalid()).isTrue();
        org.mockito.Mockito.verifyNoInteractions(service);
    }

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private PaymentService service;

    @Test
    void retrievesExistingRequestNumberForSessionOwner() throws Exception {
        when(service.requestNo(7L,9L)).thenReturn("old-browser-request");
        mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get("/api/orders/9/payment/request")
                        .sessionAttr(com.joylink.shared.security.SessionKeys.USER_ID,7L))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.requestNo").value("old-browser-request"));
    }

    @Test
    void paymentRequiresLogin() throws Exception {
        mockMvc.perform(post("/api/orders/9/payment")
                        .contentType("application/json")
                        .content("{\"requestNo\":\"req-1\"}"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("AUTHENTICATION_REQUIRED"));
    }

    @Test
    void paymentUsesSessionUserAndRequestNumber() throws Exception {
        when(service.pay(7L, 9L, "req-1")).thenReturn(PaymentResult.success(
                new PaymentResponse(9L, "JL9", "req-1", PaymentStatus.SUCCESS, OrderStatus.PENDING_SHIPMENT,
                        new BigDecimal("164.00"))));

        mockMvc.perform(post("/api/orders/9/payment")
                        .sessionAttr(com.joylink.shared.security.SessionKeys.USER_ID, 7L)
                        .contentType("application/json")
                        .content("{\"requestNo\":\"req-1\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.paymentStatus").value("SUCCESS"))
                .andExpect(jsonPath("$.orderStatus").value("PENDING_SHIPMENT"));

        verify(service).pay(7L, 9L, "req-1");
    }

    @Test
    void invalidRequestNumberIsRejected() throws Exception {
        mockMvc.perform(post("/api/orders/9/payment")
                        .sessionAttr(com.joylink.shared.security.SessionKeys.USER_ID, 7L)
                        .contentType("application/json")
                        .content("{\"requestNo\":\"\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_PAYMENT_REQUEST"));
    }

    @Test
    void insufficientStockReturnsConflictWithoutPretendingSuccess() throws Exception {
        when(service.pay(7L, 9L, "req-1")).thenReturn(PaymentResult.failure(
                new PaymentResponse(9L, "JL9", "req-1", PaymentStatus.FAILED, OrderStatus.PENDING_PAYMENT,
                        new BigDecimal("164.00")),
                ErrorCode.INSUFFICIENT_STOCK, "卡带可用库存不足，支付未完成"));

        mockMvc.perform(post("/api/orders/9/payment")
                        .sessionAttr(com.joylink.shared.security.SessionKeys.USER_ID, 7L)
                        .contentType("application/json")
                        .content("{\"requestNo\":\"req-1\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("INSUFFICIENT_STOCK"))
                .andExpect(jsonPath("$.requestNo").value("req-1"));
    }
}
