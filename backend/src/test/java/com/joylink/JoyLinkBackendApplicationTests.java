package com.joylink;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import com.joylink.account.address.mapper.UserAddressMapper;
import com.joylink.account.auth.mapper.UserAccountMapper;
import com.joylink.catalog.mapper.GameCatalogMapper;
import com.joylink.order.cart.mapper.RentalCartMapper;
import com.joylink.order.mapper.RentalOrderMapper;
import com.joylink.order.payment.mapper.PaymentMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class JoyLinkBackendApplicationTests {
    @MockitoBean private com.joylink.catalog.mapper.InventoryMapper inventoryMapper;
    @MockitoBean private com.joylink.shared.audit.mapper.OperationLogMapper operationLogMapper;
    @MockitoBean private org.springframework.transaction.PlatformTransactionManager transactions;

    @MockitoBean
    private com.joylink.notification.mapper.ShipmentEmailMapper shipmentEmailMapper;

    @MockitoBean
    private com.joylink.order.shipment.mapper.ShipmentMapper shipmentMapper;

	@Autowired
	private MockMvc mockMvc;

	@MockitoBean
	private GameCatalogMapper gameCatalogMapper;

	@MockitoBean
	private UserAccountMapper userAccountMapper;

	@MockitoBean
	private RentalCartMapper rentalCartMapper;

	@MockitoBean
	private UserAddressMapper userAddressMapper;

	@MockitoBean
	private RentalOrderMapper rentalOrderMapper;

	@MockitoBean
	private PaymentMapper paymentMapper;

	@Test
	void contextLoads() {
	}

    @Test
    void frameworkErrorsRetainProtocolStatusAndSharedErrorShape() throws Exception {
        mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put("/api/orders/1"))
                .andExpect(status().isMethodNotAllowed())
                .andExpect(jsonPath("$.code").value("INVALID_REQUEST"));
        mockMvc.perform(get("/api/not-a-route"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").exists());
        mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post("/api/auth/login")
                .contentType("text/plain").content("unexpected"))
                .andExpect(status().isUnsupportedMediaType())
                .andExpect(jsonPath("$.code").value("INVALID_REQUEST"));
    }

	@Test
	void healthIsAvailableWithoutExposingConfigurationOrDetails() throws Exception {
		mockMvc.perform(get("/actuator/health"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.status").value("UP"))
				.andExpect(jsonPath("$.components").doesNotExist());
		mockMvc.perform(get("/actuator/env"))
				.andExpect(status().isNotFound());
	}

	@Test
	void openApiDescribesControllersAfterPackageMoves() throws Exception {
		mockMvc.perform(get("/v3/api-docs"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.paths['/api/catalog/games'].get").exists())
				.andExpect(jsonPath("$.paths['/api/auth/login'].post").exists())
				.andExpect(jsonPath("$.paths['/api/addresses'].post").exists())
				.andExpect(jsonPath("$.paths['/api/cart'].get").exists())
				.andExpect(jsonPath("$.paths['/api/orders'].post").exists())
				.andExpect(jsonPath("$.paths['/api/orders/{orderId}/payment'].post").exists())
				.andExpect(jsonPath("$.paths['/api/orders/{orderId}/receipt'].post").exists())
				.andExpect(jsonPath("$.paths['/api/admin/orders/{orderId}/shipment'].post").exists())
				.andExpect(jsonPath("$.paths['/api/admin/orders/{orderId}/shipment-email'].post").exists());
	}

}
