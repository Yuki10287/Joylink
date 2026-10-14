package com.joylink.notification;

import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
import java.util.Optional;
import com.joylink.account.auth.controller.AuthController;
import com.joylink.account.auth.dto.AuthUserResponse;
import com.joylink.account.auth.service.AuthService;
import com.joylink.account.auth.service.CurrentUser;
import com.joylink.notification.controller.ShipmentEmailController;
import com.joylink.notification.dto.EmailDeliveryResponse;
import com.joylink.notification.service.ShipmentEmailService;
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
    @MockitoBean ShipmentEmailService emails;

    @Test
    void guestAndCustomerCannotReadOrSend() throws Exception {
        when(auth.findActiveUser(7)).thenReturn(Optional.of(new AuthUserResponse(7L,"c@example.com","C","CUSTOMER")));
        for (var request : java.util.List.of(get("/api/admin/orders/101/shipment-email"),post("/api/admin/orders/101/shipment-email"))) {
            mvc.perform(request).andExpect(status().isUnauthorized());
            mvc.perform(request.sessionAttr(AuthController.SESSION_USER_ID,7L)).andExpect(status().isForbidden());
        }
        verifyNoInteractions(emails);
    }

    @Test
    void adminCanReadAndExplicitlySendWithoutSupplyingRecipient() throws Exception {
        when(auth.findActiveUser(8)).thenReturn(Optional.of(new AuthUserResponse(8L,"a@example.com","A","ADMIN")));
        var result = new EmailDeliveryResponse("FAILED",1,"SMTP_SEND_FAILED",null,true);
        when(emails.send(101)).thenReturn(result);
        when(emails.get(101)).thenReturn(result);
        mvc.perform(post("/api/admin/orders/101/shipment-email").sessionAttr(AuthController.SESSION_USER_ID,8L))
                .andExpect(status().isOk()).andExpect(jsonPath("$.status").value("FAILED"));
        mvc.perform(get("/api/admin/orders/101/shipment-email").sessionAttr(AuthController.SESSION_USER_ID,8L))
                .andExpect(status().isOk()).andExpect(jsonPath("$.attemptCount").value(1));
        verify(emails).send(101);
    }
}
