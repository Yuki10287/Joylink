package com.joylink.account.address.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import com.joylink.account.address.dto.AddressResponse;
import com.joylink.account.address.exception.AddressNotFoundException;
import com.joylink.account.address.service.UserAddressService;
import com.joylink.account.auth.model.AccountRole;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@org.springframework.context.annotation.Import(com.joylink.shared.security.CurrentUser.class)
@WebMvcTest({UserAddressController.class, UserAddressExceptionHandler.class})
// AI 辅助：地址会话隔离、请求校验和状态码测试经 Codex 协助整理。
class UserAddressControllerTest {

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
        mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get("/api/addresses").session(session))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("AUTHENTICATION_REQUIRED"));
        org.assertj.core.api.Assertions.assertThat(session.isInvalid()).isTrue();
        org.mockito.Mockito.verifyNoInteractions(service);
    }

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private UserAddressService service;

    @Test
    void addressListRequiresLoggedInSession() throws Exception {
        mockMvc.perform(get("/api/addresses"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("AUTHENTICATION_REQUIRED"));
    }

    @Test
    void listUsesSessionUser() throws Exception {
        when(service.list(7L)).thenReturn(List.of(response(8L, true)));

        mockMvc.perform(get("/api/addresses")
                        .sessionAttr(com.joylink.shared.security.SessionKeys.USER_ID, 7L))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value(8))
                .andExpect(jsonPath("$[0].isDefault").value(true));

        verify(service).list(7L);
    }

    @Test
    void createReturnsCreatedAddress() throws Exception {
        when(service.create(org.mockito.ArgumentMatchers.eq(7L), any()))
                .thenReturn(response(8L, true));

        mockMvc.perform(post("/api/addresses")
                        .sessionAttr(com.joylink.shared.security.SessionKeys.USER_ID, 7L)
                        .contentType("application/json")
                        .content(validJson(true)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(8))
                .andExpect(jsonPath("$.isDefault").value(true));
    }

    @Test
    void invalidAddressPayloadReturnsBadRequest() throws Exception {
        mockMvc.perform(post("/api/addresses")
                        .sessionAttr(com.joylink.shared.security.SessionKeys.USER_ID, 7L)
                        .contentType("application/json")
                        .content("{\"receiverName\":\"\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_ADDRESS_REQUEST"));
    }

    @Test
    void updateAndSetDefaultUseSessionUserAndAddressId() throws Exception {
        when(service.update(org.mockito.ArgumentMatchers.eq(7L), org.mockito.ArgumentMatchers.eq(8L), any()))
                .thenReturn(response(8L, false));
        when(service.setDefault(7L, 8L)).thenReturn(response(8L, true));

        mockMvc.perform(put("/api/addresses/8")
                        .sessionAttr(com.joylink.shared.security.SessionKeys.USER_ID, 7L)
                        .contentType("application/json")
                        .content(validJson(false)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.isDefault").value(false));
        mockMvc.perform(put("/api/addresses/8/default")
                        .sessionAttr(com.joylink.shared.security.SessionKeys.USER_ID, 7L))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.isDefault").value(true));

        verify(service).update(org.mockito.ArgumentMatchers.eq(7L), org.mockito.ArgumentMatchers.eq(8L), any());
        verify(service).setDefault(7L, 8L);
    }

    @Test
    void missingAddressMapsToNotFound() throws Exception {
        when(service.setDefault(7L, 999L)).thenThrow(new AddressNotFoundException());

        mockMvc.perform(put("/api/addresses/999/default")
                        .sessionAttr(com.joylink.shared.security.SessionKeys.USER_ID, 7L))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("ADDRESS_NOT_FOUND"));
    }

    @Test
    void deleteReturnsNoContent() throws Exception {
        mockMvc.perform(delete("/api/addresses/8")
                        .sessionAttr(com.joylink.shared.security.SessionKeys.USER_ID, 7L))
                .andExpect(status().isNoContent());

        verify(service).delete(7L, 8L);
    }

    private String validJson(boolean isDefault) {
        return "{\"receiverName\":\"小 Joy\",\"phone\":\"13800138000\","
                + "\"province\":\"广东省\",\"city\":\"广州市\",\"district\":\"番禺区\","
                + "\"detail\":\"大学城一路 1 号\",\"postalCode\":\"510000\","
                + "\"isDefault\":" + isDefault + "}";
    }

    private AddressResponse response(long id, boolean isDefault) {
        return new AddressResponse(id, "小 Joy", "13800138000", "广东省", "广州市",
                "番禺区", "大学城一路 1 号", "510000", isDefault);
    }
}
