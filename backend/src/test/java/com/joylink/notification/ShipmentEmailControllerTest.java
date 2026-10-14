package com.joylink.notification;

import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
import com.joylink.account.auth.dto.AuthUserResponse;
import com.joylink.account.auth.model.AccountRole;
import com.joylink.account.auth.service.AuthService;
import com.joylink.notification.dto.EmailDeliveryResponse;
import com.joylink.notification.model.EmailError;
import com.joylink.notification.model.EmailStatus;
import com.joylink.order.shipment.controller.ShipmentEmailController;
import com.joylink.order.shipment.service.ShipmentService;
import com.joylink.shared.security.CurrentUser;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(ShipmentEmailController.class)
@Import(CurrentUser.class)
class ShipmentEmailControllerTest {
    @Autowired MockMvc mvc;
    @MockitoBean AuthService auth;
    @MockitoBean ShipmentService orders;

    @Test
    void guestAndCustomerCannotReadOrSend() throws Exception {
        when(auth.findActiveUser(7)).thenReturn(Optional.of(new AuthUserResponse(7L,"c@example.com","C",AccountRole.CUSTOMER)));
        for (var request : java.util.List.of(get("/api/admin/orders/101/shipment-email"),post("/api/admin/orders/101/shipment-email"))) {
            mvc.perform(request).andExpect(status().isUnauthorized());
            mvc.perform(request.sessionAttr(com.joylink.shared.security.SessionKeys.USER_ID,7L)).andExpect(status().isForbidden());
        }
        verifyNoInteractions(orders);
    }

    @Test
    void adminCanReadAndExplicitlySendWithoutSupplyingRecipient() throws Exception {
        when(auth.findActiveUser(8)).thenReturn(Optional.of(new AuthUserResponse(8L,"a@example.com","A",AccountRole.ADMIN)));
        var result = new EmailDeliveryResponse(EmailStatus.FAILED,1,EmailError.SMTP_SEND_FAILED,null,true);
        when(orders.sendEmail(101)).thenReturn(result);
        when(orders.getEmail(101)).thenReturn(result);
        mvc.perform(post("/api/admin/orders/101/shipment-email").sessionAttr(com.joylink.shared.security.SessionKeys.USER_ID,8L))
                .andExpect(status().isOk()).andExpect(jsonPath("$.status").value("FAILED"));
        mvc.perform(get("/api/admin/orders/101/shipment-email").sessionAttr(com.joylink.shared.security.SessionKeys.USER_ID,8L))
                .andExpect(status().isOk()).andExpect(jsonPath("$.attemptCount").value(1));
        verify(orders).sendEmail(101);
    }
}
