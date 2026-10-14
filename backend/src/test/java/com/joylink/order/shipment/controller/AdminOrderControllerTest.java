package com.joylink.order.shipment.controller;

import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import com.joylink.account.auth.controller.AuthController;
import com.joylink.account.auth.dto.AuthUserResponse;
import com.joylink.account.auth.service.AuthService;
import com.joylink.account.auth.service.CurrentUser;
import com.joylink.order.controller.RentalOrderExceptionHandler;
import com.joylink.order.exception.OrderNotFoundException;
import com.joylink.order.shipment.exception.ShipmentStateException;
import com.joylink.order.shipment.service.ShipmentService;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest({AdminOrderController.class, RentalOrderExceptionHandler.class})
@Import(CurrentUser.class)
class AdminOrderControllerTest {
    @Autowired MockMvc mvc;
    @MockitoBean AuthService auth;
    @MockitoBean ShipmentService service;

    void role(String role) {
        when(auth.findActiveUser(8L)).thenReturn(Optional.of(new AuthUserResponse(8L,"admin@example.com","Test",role)));
    }

    @Test
    void guestCannotReadOrShip() throws Exception {
        mvc.perform(get("/api/admin/orders")).andExpect(status().isUnauthorized());
        mvc.perform(post("/api/admin/orders/101/shipment").contentType("application/json")
                .content("{\"carrier\":\"Demo\",\"trackingNo\":\"101\"}"))
                .andExpect(status().isUnauthorized());
        verifyNoInteractions(service);
    }

    @Test
    void customerCannotAccessAdminEndpoints() throws Exception {
        role("CUSTOMER");
        mvc.perform(get("/api/admin/orders/101").sessionAttr(AuthController.SESSION_USER_ID,8L))
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("ADMIN_REQUIRED"));
        mvc.perform(post("/api/admin/orders/101/shipment").sessionAttr(AuthController.SESSION_USER_ID,8L)
                .contentType("application/json").content("{\"carrier\":\"Demo\",\"trackingNo\":\"101\"}"))
                .andExpect(status().isForbidden());
        verifyNoInteractions(service);
    }

    @Test
    void listPassesBoundedPagingAndStatus() throws Exception {
        role("ADMIN");
        mvc.perform(get("/api/admin/orders").param("status","PENDING_SHIPMENT").param("page","2")
                .sessionAttr(AuthController.SESSION_USER_ID,8L)).andExpect(status().isOk());
        verify(service).list("PENDING_SHIPMENT",2,10);
    }

    @Test
    void shipUsesSessionAdministratorNotBodyIdentity() throws Exception {
        role("ADMIN");
        mvc.perform(post("/api/admin/orders/101/shipment").sessionAttr(AuthController.SESSION_USER_ID,8L)
                .contentType("application/json").content("{\"carrier\":\"Demo\",\"trackingNo\":\"101\",\"adminId\":99}"))
                .andExpect(status().isOk());
        verify(service).ship(8,101,"Demo","101");
    }

    @Test
    void invalidBodiesNeverReachShipmentService() throws Exception {
        role("ADMIN");
        for (String body : new String[]{"{}", "{\"carrier\":\" \",\"trackingNo\":\"101\"}",
                "{\"carrier\":\"Demo\",\"trackingNo\":\"" + "x".repeat(101) + "\"}"}) {
            mvc.perform(post("/api/admin/orders/101/shipment").sessionAttr(AuthController.SESSION_USER_ID,8L)
                    .contentType("application/json").content(body))
                    .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("INVALID_ORDER_REQUEST"));
        }
        verifyNoInteractions(service);
    }

    @Test
    void stateConflictMapsTo409() throws Exception {
        role("ADMIN");
        when(service.ship(8,101,"Demo","101")).thenThrow(new ShipmentStateException());
        mvc.perform(post("/api/admin/orders/101/shipment").sessionAttr(AuthController.SESSION_USER_ID,8L)
                .contentType("application/json").content("{\"carrier\":\"Demo\",\"trackingNo\":\"101\"}"))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("SHIPMENT_STATE_CONFLICT"));
    }

    @Test
    void absentOrderMapsTo404() throws Exception {
        role("ADMIN");
        when(service.get(999)).thenThrow(new OrderNotFoundException());
        mvc.perform(get("/api/admin/orders/999").sessionAttr(AuthController.SESSION_USER_ID,8L))
                .andExpect(status().isNotFound()).andExpect(jsonPath("$.code").value("ORDER_NOT_FOUND"));
    }
}
