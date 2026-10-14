package com.joylink.order.controller;

import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import com.joylink.account.auth.controller.AuthController;
import com.joylink.order.dto.OrderResponse;
import com.joylink.order.exception.EmptyCartException;
import com.joylink.order.service.RentalOrderService;

@WebMvcTest({RentalOrderController.class, RentalOrderExceptionHandler.class})
class RentalOrderControllerTest {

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
                        .sessionAttr(AuthController.SESSION_USER_ID, 7L)
                        .contentType("application/json")
                        .content("{\"addressId\":8}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("PENDING_PAYMENT"));

        verify(service).create(7L, 8L);
    }

    @Test
    void missingAddressIdReturnsBadRequest() throws Exception {
        mockMvc.perform(post("/api/orders")
                        .sessionAttr(AuthController.SESSION_USER_ID, 7L)
                        .contentType("application/json")
                        .content("{}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_ORDER_REQUEST"));
    }

    @Test
    void emptyCartMapsToConflict() throws Exception {
        when(service.create(7L, 8L)).thenThrow(new EmptyCartException());

        mockMvc.perform(post("/api/orders")
                        .sessionAttr(AuthController.SESSION_USER_ID, 7L)
                        .contentType("application/json")
                        .content("{\"addressId\":8}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("EMPTY_CART"));
    }

    @Test
    void listAndDetailUseSessionUser() throws Exception {
        when(service.list(7L)).thenReturn(List.of(response()));
        when(service.getById(7L, 900L)).thenReturn(response());

        mockMvc.perform(get("/api/orders")
                        .sessionAttr(AuthController.SESSION_USER_ID, 7L))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value(900));
        mockMvc.perform(get("/api/orders/900")
                        .sessionAttr(AuthController.SESSION_USER_ID, 7L))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.orderNo").value("JLTEST001"));

        verify(service).list(7L);
        verify(service).getById(7L, 900L);
    }

    private OrderResponse response() {
        return new OrderResponse(900L, "JLTEST001", "PENDING_PAYMENT", 3,
                new BigDecimal("36.00"), new BigDecimal("80.00"), new BigDecimal("116.00"),
                LocalDateTime.of(2026, 9, 30, 20, 0), null, List.of(), List.of());
    }
}
