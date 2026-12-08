package com.joylink.shared.config;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.exc.InvalidFormatException;
import com.joylink.account.mapper.AccountMapper;
import com.joylink.account.security.AccountUserDetailsService;
import com.joylink.account.service.AddressService;
import com.joylink.catalog.service.CatalogService;
import com.joylink.catalog.service.InventoryService;
import com.joylink.notification.dto.MailAttemptView;
import com.joylink.notification.enums.MailAttemptState;
import com.joylink.notification.service.ShipmentNoticeService;
import com.joylink.order.dto.CartView;
import com.joylink.order.dto.CheckoutRequest;
import com.joylink.order.dto.ConfirmationView;
import com.joylink.order.dto.OrderSummary;
import com.joylink.order.dto.OrderListItem;
import com.joylink.order.dto.OrderView;
import com.joylink.order.entity.RentalOrder;
import com.joylink.order.enums.OrderStatus;
import com.joylink.order.service.CartService;
import com.joylink.order.service.OrderService;
import com.joylink.order.service.OrderStatisticsService;
import com.joylink.shared.audit.OperationLogService;
import com.joylink.shared.audit.OperationLogView;
import com.joylink.shared.audit.enums.ActorKind;
import com.joylink.shared.audit.enums.EntityType;
import com.joylink.shared.audit.enums.OperationAction;
import com.joylink.shared.audit.enums.OperationResult;
import com.joylink.shared.audit.enums.OperationSource;
import jakarta.servlet.http.Cookie;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.web.ServerProperties;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationContext;
import org.springframework.context.annotation.Import;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.provisioning.InMemoryUserDetailsManager;
import org.springframework.security.web.authentication.session.SessionAuthenticationStrategy;
import org.springframework.security.web.context.SecurityContextRepository;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RestController;
import io.swagger.v3.oas.annotations.Hidden;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;


@SpringBootTest(properties = "spring.config.import=")
@ActiveProfiles("test")
@AutoConfigureMockMvc
@Import({InfrastructureConfigurationTests.ProbeController.class, MockMvcContextConfiguration.class})
@MockitoBean(types = {ShipmentNoticeService.class, com.joylink.notification.MailApiClient.class,
        OrderStatisticsService.class, AddressService.class, CatalogService.class, InventoryService.class, OperationLogService.class,
        CartService.class, OrderService.class})
class InfrastructureConfigurationTests {
    @MockitoBean AccountMapper accounts;
    @Autowired MockMvc mvc;
    @Autowired ApplicationContext context;
    @Autowired ObjectMapper mapper;
    @Autowired PasswordEncoder encoder;
    @Autowired SecurityContextRepository contextRepository;
    @Autowired SessionAuthenticationStrategy sessionStrategy;

    @Test
    void customerListEnforcesTheRealSessionRoleAndQueryValidation() throws Exception {
        com.baomidou.mybatisplus.core.metadata.TableInfoHelper.initTableInfo(
                new org.apache.ibatis.builder.MapperBuilderAssistant(
                        new com.baomidou.mybatisplus.core.MybatisConfiguration(), "customer-role-test"),
                com.joylink.account.entity.Account.class);
        mvc.perform(get("/api/admin/customers")).andExpect(status().isUnauthorized());
        for (var role : com.joylink.account.AccountRole.values()) {
            var account = new com.joylink.account.entity.Account();
            account.setId(9L); account.setUsername("role_probe"); account.setNickname("测试");
            account.setPasswordHash("unused"); account.setAuthVersion(0L); account.setRole(role);
            var principal = new com.joylink.account.security.AccountPrincipal(account);
            var security = SecurityContextHolder.createEmptyContext();
            security.setAuthentication(UsernamePasswordAuthenticationToken.authenticated(principal, null, principal.getAuthorities()));
            var session = new MockHttpSession();
            session.setAttribute(org.springframework.security.web.context.HttpSessionSecurityContextRepository.SPRING_SECURITY_CONTEXT_KEY, security);
            org.mockito.Mockito.when(accounts.selectOne(org.mockito.ArgumentMatchers.any())).thenReturn(account);
            org.mockito.Mockito.doAnswer(call -> {
                        com.baomidou.mybatisplus.extension.plugins.pagination.Page<com.joylink.account.entity.Account> page = call.getArgument(0);
                        page.setRecords(List.of()); page.setTotal(0); return page;
                    }).when(accounts).selectPage(org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.any());
            if (role == com.joylink.account.AccountRole.ADMIN) {
                mvc.perform(get("/api/admin/customers").session(session)).andExpect(status().isOk())
                        .andExpect(jsonPath("$.data.total").value(0));
                mvc.perform(get("/api/admin/customers").session(session).param("pageSize", "101"))
                        .andExpect(status().isBadRequest());
            } else {
                mvc.perform(get("/api/admin/customers").session(session)).andExpect(status().isForbidden());
            }
        }
    }

    @Test
    void customerManagementContractIsGeneratedFromControllers() throws Exception {
        mvc.perform(get("/api/v3/api-docs")).andExpect(status().isOk())
                .andExpect(jsonPath("$.paths['/admin/customers'].get.operationId").value("listAdminCustomers"))
                .andExpect(jsonPath("$.paths['/admin/customers/{customerId}/profile'].put.operationId").value("updateAdminCustomer"))
                .andExpect(jsonPath("$.paths['/admin/customers/{customerId}/visits'].get.operationId").value("listCustomerGameVisits"))
                .andExpect(jsonPath("$.paths['/games/{id}/visits'].post.operationId").value("recordGameVisit"));
        if (Boolean.getBoolean("joylink.openapi.export")) {
            var generated = mvc.perform(get("/api/v3/api-docs")).andExpect(status().isOk())
                    .andReturn().getResponse().getContentAsByteArray();
            var contract = (com.fasterxml.jackson.databind.node.ObjectNode) mapper.readTree(generated);
            contract.putArray("servers").addObject().put("url", "/api");
            java.nio.file.Files.write(java.nio.file.Path.of("target/customer-openapi.json"), mapper.writeValueAsBytes(contract));
        }
    }

    @Test
    void bootSuppliesHealthAndApiMetadata() throws Exception {
        mvc.perform(get("/api/actuator/health")).andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("UP"))
                .andExpect(jsonPath("$.components").doesNotExist());
        mvc.perform(get("/api/v3/api-docs")).andExpect(status().isOk())
                .andExpect(jsonPath("$.info.title").value("JoyLink API"))
                .andExpect(jsonPath("$.info.version").value("1.8"))
                .andExpect(jsonPath("$.components.schemas.OrderListItem.properties.games.type").value("array"))
                .andExpect(jsonPath("$.components.schemas.OrderGamePreview.properties.gameId.type").value("string"))
                .andExpect(jsonPath("$.components.schemas.OrderGamePreview.properties.orderId").doesNotExist())
                .andExpect(jsonPath("$.components.schemas.AccountProfile.properties.id.type").value("string"))
                .andExpect(jsonPath("$.components.schemas.AddressView.properties.id.type").value("string"))
                .andExpect(jsonPath("$.components.schemas.CategoryView.properties.id.type").value("string"))
                .andExpect(jsonPath("$.components.schemas.GameView.properties.id.type").value("string"))
                .andExpect(jsonPath("$.components.schemas.GameView.properties.dailyRent.type").value("string"))
                .andExpect(jsonPath("$.components.schemas.OrderView.properties.id.type").value("string"))
                .andExpect(jsonPath("$.components.schemas.OrderView.properties.totalAmount.type").value("string"))
                .andExpect(jsonPath("$.components.schemas.CheckoutRequest.properties.gameIds.items.type").value("string"))
                .andExpect(jsonPath("$.components.schemas.CheckoutRequest.properties.gameIds.uniqueItems").value(true))
                .andExpect(jsonPath("$.components.schemas.CheckoutRequest.properties.addressId.type").value("string"));
    }

    @Test
    void openApiDescribesSessionCsrfAndActualErrorResponses() throws Exception {
        var api = mapper.readTree(mvc.perform(get("/api/v3/api-docs")).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString());
        var session = api.at("/components/securitySchemes/sessionCookie");
        assertThat(session.path("type").asText()).isEqualTo("apiKey");
        assertThat(session.path("in").asText()).isEqualTo("cookie");
        assertThat(session.path("name").asText()).isEqualTo("JSESSIONID");
        var publicOperations = Set.of("get /auth/csrf", "post /auth/register",
                "post /auth/login", "get /categories", "get /games", "get /games/{id}");
        api.path("paths").properties().forEach(path -> {
            path.getValue().properties().forEach(entry -> {
                var operation = entry.getValue();
                boolean publicAccess = publicOperations.contains(entry.getKey() + " " + path.getKey());
                assertThat(operation.path("security").isEmpty()).isEqualTo(publicAccess);
                if (!publicAccess) assertThat(operation.path("responses").has("401")).isTrue();
                assertThat(operation.path("responses").has("500")).isTrue();
                assertThat(operation.path("responses").has("200") || operation.path("responses").has("201")).isTrue();
                if (Set.of("post", "put", "delete").contains(entry.getKey())) {
                    assertThat(operation.path("parameters").findValuesAsText("$ref"))
                            .contains("#/components/parameters/CsrfToken");
                    assertThat(operation.path("responses").has("403")).isTrue();
                }
                operation.path("responses").forEach(response -> {
                    if (response.has("content")) {
                        assertThat(response.path("content").has("application/json")).isTrue();
                        assertThat(response.path("content").has("*/*")).isFalse();
                    }
                });
            });
        });
        assertThat(api.at("/paths/~1auth~1register/post/responses").has("409")).isTrue();
        assertThat(api.at("/paths/~1orders~1{orderId}~1payment/post/responses").has("409")).isTrue();
        var shipmentUnavailable = api.at("/paths/~1admin~1orders~1{orderId}~1shipment/post/responses/503");
        assertThat(shipmentUnavailable.path("description").asText())
                .contains("发货事务已提交且不会回滚", "GET /api/admin/orders/{orderId}",
                        "GET /api/admin/orders/{orderId}/shipment-notice", "不能直接判定发货失败或自动重放发货请求");
        assertThat(shipmentUnavailable.at("/content/application~1json/schema/$ref").asText())
                .isEqualTo("#/components/schemas/ErrorResponse");
        assertThat(api.at("/components/responses/Error400/content/application~1json/schema/$ref").asText())
                .isEqualTo("#/components/schemas/ErrorResponse");
        assertThat(api.at("/components/schemas/ErrorResponse/required"))
                .isEqualTo(mapper.valueToTree(List.of("code", "data", "errors", "message", "requestId")));
        assertThat(api.at("/components/schemas/ValidationError").isMissingNode()).isFalse();
    }

    @Test
    void openApiDescribesFlatQueriesValidationAndResponseShapes() throws Exception {
        var api = mapper.readTree(mvc.perform(get("/api/v3/api-docs")).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString());
        for (String path : List.of("/games", "/admin/games", "/orders", "/admin/orders",
                "/admin/operation-logs", "/admin/orders/{orderId}/shipment-notice/attempts")) {
            var parameters = api.path("paths").path(path).path("get").path("parameters");
            assertThat(parameters.findValuesAsText("name")).doesNotContain("query").contains("page", "pageSize");
            parameters.forEach(parameter -> {
                if ("page".equals(parameter.path("name").asText()) || "pageSize".equals(parameter.path("name").asText())) {
                    assertThat(parameter.path("required").asBoolean()).isFalse();
                    assertThat(parameter.path("schema").has("default")).isTrue();
                }
            });
        }
        for (String field : List.of("recipientName", "addressText")) {
            assertThat(api.at("/components/schemas/AddressRequest/properties/" + field + "/minLength").asInt()).isEqualTo(1);
        }
        assertThat(api.at("/components/schemas/UpdateProfileRequest/properties/nickname/minLength").asInt()).isEqualTo(1);
        assertThat(api.at("/components/schemas/RegisterRequest/properties/nickname/minLength").asInt()).isZero();
        assertThat(api.at("/components/schemas/RegisterRequest/properties/username/pattern").asText())
                .isEqualTo("^[A-Za-z0-9_]{3,30}$");
        assertThat(api.at("/components/schemas/AddressRequest/properties/phone/pattern").asText())
                .isEqualTo("^[0-9]{11}$");
        assertThat(api.at("/components/schemas/GameRequest/properties/categoryId/type").asText()).isEqualTo("string");
        for (String name : List.of("GameRequest", "CreateGameRequest")) {
            var schema = api.at("/components/schemas/" + name);
            assertThat(mapper.convertValue(schema.path("required"), new TypeReference<List<String>>() {}))
                    .contains("description", "coverUrl");
            var description = schema.at("/properties/description");
            assertThat(description.path("minLength").asInt()).isEqualTo(1);
            assertThat(description.path("maxLength").asInt()).isEqualTo(2000);
            assertThat(description.path("description").asText()).contains("不能全部为空白");
        }
        var returned = api.at("/components/schemas/ReturnCompletionRequest");
        assertThat(returned.path("type").asText()).isEqualTo("object");
        assertThat(returned.has("additionalProperties")).isTrue();
        assertThat(returned.path("additionalProperties").asBoolean()).isFalse();
        var publicGame = api.at("/components/schemas/PublicGameView/properties");
        assertThat(publicGame.has("availableStock")).isTrue();
        assertThat(publicGame.has("totalStock")).isFalse();
        assertThat(publicGame.has("occupiedStock")).isFalse();
        assertThat(api.at("/components/schemas/GameView/properties").has("totalStock")).isTrue();
        assertThat(api.at("/components/schemas/ApiResponseVoid/properties/data/type").asText()).isEqualTo("null");
        assertThat(api.at("/components/schemas/ApiResponsePublicGameView/properties/data/type").asText()).isNotEqualTo("null");
        api.at("/components/schemas").properties().forEach(schema -> {
            if (schema.getKey().startsWith("ApiResponse")) {
                assertThat(schema.getValue().path("required"))
                        .isEqualTo(mapper.valueToTree(List.of("code", "data", "message", "requestId")));
            }
        });
    }

    @Test
    void openApiRequiredFieldsAndNullsMatchSerializedResponseDtos() throws Exception {
        var api = mapper.readTree(mvc.perform(get("/api/v3/api-docs")).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString());
        var schemas = api.at("/components/schemas");
        var stringListType = new TypeReference<List<String>>() {};
        for (String name : List.of("AccountProfile", "AddressView", "CategoryView", "GameView", "PublicGameView",
                "RentalGameView", "CartView", "ConfirmationView", "OrderItemView", "OrderStatistics",
                "GameRentalCount", "OrderListItem", "OrderGamePreview", "OrderView", "MailAttemptView", "ShipmentNoticeView",
                "OperationLogView")) {
            var schema = schemas.path(name);
            assertThat(schema.path("required")).as(name).isNotEmpty();
            var names = schema.path("properties").properties().stream().map(Map.Entry::getKey).toList();
            assertThat(mapper.convertValue(schema.path("required"), stringListType)).as(name)
                    .containsExactlyInAnyOrderElementsOf(names);
        }
        var now = LocalDateTime.of(2026, 10, 16, 0, 0);
        var pending = new RentalOrder();
        pending.setId(1L);
        pending.setCustomerId(2L);
        pending.setStatus(OrderStatus.PENDING_PAYMENT);
        pending.setRentalDays(3);
        pending.setRentAmount(new BigDecimal("6.00"));
        pending.setDepositAmount(new BigDecimal("80.00"));
        pending.setCreatedAt(now);
        pending.setPaymentDueAt(now.plusMinutes(5));
        pending.setRecipientName("测试收件人");
        pending.setPhone("13800000000");
        pending.setAddressText("测试地址");
        Map<String, Object> examples = Map.of(
                "OrderListItem", new OrderListItem(OrderSummary.from(pending, 0), List.of()),
                "OrderView", OrderView.from(pending, List.of(), 0, List.of()),
                "CartView", CartView.from(null, List.of()),
                "ConfirmationView", new ConfirmationView(UUID.randomUUID(), new CheckoutRequest(List.of(1L), 3, 1L), null),
                "MailAttemptView", new MailAttemptView(1L, null, MailAttemptState.PENDING, now, now, null),
                "OperationLogView", new OperationLogView(1L, ActorKind.SYSTEM, null, OperationSource.SCHEDULER,
                        OperationAction.ORDER_CANCEL, EntityType.ORDER, null, OperationResult.FAILED, null, now, now));
        examples.forEach((name, example) -> {
            JsonNode body = mapper.valueToTree(example);
            var schema = schemas.path(name);
            assertThat(body.properties().stream().map(Map.Entry::getKey).toList())
                    .containsExactlyInAnyOrderElementsOf(mapper.convertValue(schema.path("required"), stringListType));
            body.properties().forEach(field -> {
                var property = schema.path("properties").path(field.getKey());
                if (field.getValue().isNull()) {
                    assertThat(property.path("type")).as(name + "." + field.getKey())
                            .contains(mapper.getNodeFactory().textNode("null"));
                    if (property.has("enum")) {
                        assertThat(property.path("enum")).containsOnlyOnce(mapper.getNodeFactory().nullNode());
                    }
                    assertThat(property.has("$ref")).isFalse();
                }
            });
        });
        assertThat(schemas.at("/ApiResponseOrderView/properties/data/description").asText()).doesNotContain("null");
        assertThat(schemas.at("/OperationLogView/properties/detail").has("$ref")).isFalse();
    }

    @Test
    void openApiUsesStableOperationNamesAndApplicableQueryConstraints() throws Exception {
        var api = mapper.readTree(mvc.perform(get("/api/v3/api-docs")).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString());
        var ids = new java.util.HashSet<String>();
        api.path("paths").properties().forEach(path -> {
            path.getValue().forEach(operation -> {
                var id = operation.path("operationId").asText();
                assertThat(id).matches("[a-z][a-zA-Z]+");
                assertThat(ids.add(id)).isTrue();
                operation.path("parameters").forEach(parameter -> {
                    var schema = parameter.path("schema");
                    if ("string".equals(schema.path("type").asText())) {
                        for (String keyword : List.of("minimum", "maximum", "exclusiveMinimum", "exclusiveMaximum")) {
                            assertThat(schema.has(keyword)).as(id + ":" + keyword).isFalse();
                        }
                    }
                });
            });
        });
        assertThat(api.at("/paths/~1games~1{id}/get/operationId").asText()).isEqualTo("getPublicGame");
        assertThat(api.at("/paths/~1admin~1orders/get/operationId").asText()).isEqualTo("listAdminOrders");
        assertThat(api.at("/components/schemas/TrackingRequest/properties/tracking/minLength").asInt()).isEqualTo(1);
    }

    @Test
    void decimalStringRequestIdsPreserveValuesBeyondJavascriptSafeInteger() throws Exception {
        var game = mapper.readValue("{\"categoryId\":\"9007199254740993\"}",
                com.joylink.catalog.dto.GameRequest.class);
        assertThat(game.getCategoryId()).isEqualTo(9_007_199_254_740_993L);
        var checkout = mapper.readValue(
                "{\"gameIds\":[\"9007199254740993\"],\"rentalDays\":3,\"addressId\":\"9007199254740995\"}",
                com.joylink.order.dto.CheckoutRequest.class);
        assertThat(checkout.gameIds()).containsExactly(9_007_199_254_740_993L);
        assertThat(checkout.addressId()).isEqualTo(9_007_199_254_740_995L);
    }

    @Test
    void enumOrdinalsAndUnknownValuesAreRejectedWhileIsoTimeIsPreserved() throws Exception {
        assertThat(mapper.readValue("\"READY\"", TestState.class)).isEqualTo(TestState.READY);
        assertThatThrownBy(() -> mapper.readValue("0", TestState.class)).isInstanceOf(InvalidFormatException.class);
        assertThatThrownBy(() -> mapper.readValue("\"UNKNOWN\"", TestState.class)).isInstanceOf(InvalidFormatException.class);
        assertThat(mapper.writeValueAsString(Instant.parse("2026-10-14T00:00:00Z")))
                .isEqualTo("\"2026-10-14T00:00:00Z\"");
    }

    @Test
    void bcryptHashesAreSaltedAndInvalidPasswordsFail() {
        String encoded = encoder.encode("test-password");
        assertThat(encoded).isNotEqualTo("test-password").isNotEqualTo(encoder.encode("test-password"));
        assertThat(encoder.matches("test-password", encoded)).isTrue();
        assertThat(encoder.matches("incorrect", encoded)).isFalse();
    }

    @Test
    void onlyDatabaseAccountsAreUsedForAuthentication() {
        assertThat(context.getBeansOfType(UserDetailsService.class).values())
                .singleElement().isInstanceOf(AccountUserDetailsService.class);
        assertThatThrownBy(() -> context.getBean(AuthenticationManager.class).authenticate(
                UsernamePasswordAuthenticationToken.unauthenticated("user", "password")))
                .isInstanceOf(BadCredentialsException.class);
    }

    @Test
    void registeredAuthenticationProviderIsUsedAndCredentialsAreErased() {
        var users = new InMemoryUserDetailsManager(User.withUsername("test-user")
                .password(encoder.encode("test-password")).authorities("TEST_CUSTOMER").build());
        var manager = new SecurityConfiguration().authenticationManager(users, encoder);
        var result = manager.authenticate(UsernamePasswordAuthenticationToken.unauthenticated("test-user", "test-password"));
        assertThat(result.isAuthenticated()).isTrue();
        assertThat(result.getName()).isEqualTo("test-user");
        assertThat(result.getCredentials()).isNull();
        assertThatThrownBy(() -> manager.authenticate(
                UsernamePasswordAuthenticationToken.unauthenticated("test-user", "incorrect")))
                .isInstanceOf(BadCredentialsException.class);
    }

    @Test
    void secureCookieSettingAlsoAppliesToCsrfCookie() {
        var server = new ServerProperties();
        server.getServlet().getSession().getCookie().setSecure(true);
        var repository = new SecurityConfiguration().csrfTokenRepository(server);
        var request = new MockHttpServletRequest();
        var response = new MockHttpServletResponse();
        repository.saveToken(repository.generateToken(request), request, response);
        assertThat(response.getCookie("XSRF-TOKEN").getSecure()).isTrue();
    }

    @Test
    void nativeSessionRestoresIdentityAndMethodSecurityEnforcesPermissions() throws Exception {
        mvc.perform(get("/api/__config-test/protected")).andExpect(status().isUnauthorized())
                .andExpect(header().doesNotExist("Location")).andExpect(header().doesNotExist("WWW-Authenticate"));
        mvc.perform(get("/api/__config-test/protected").session(session("TEST_CUSTOMER")))
                .andExpect(status().isOk()).andExpect(content().string("ok"));
        mvc.perform(get("/api/__config-test/admin").session(session("TEST_CUSTOMER")))
                .andExpect(status().isForbidden());
        mvc.perform(get("/api/__config-test/admin").session(session("TEST_ADMIN")))
                .andExpect(status().isOk());
        mvc.perform(get("/api/login")).andExpect(status().isUnauthorized());
    }

    @Test
    void spaCookieAndRawHeaderRoundTripAndMissingOrWrongTokensFail() throws Exception {
        Cookie token = csrfCookie();
        assertThat(token.isHttpOnly()).isFalse();
        assertThat(token.getPath()).isEqualTo("/");
        assertThat(token.getAttribute("SameSite")).isEqualTo("Lax");
        MockHttpSession session = session("TEST_CUSTOMER");
        mvc.perform(post("/api/__config-test/protected").session(session)).andExpect(status().isForbidden());
        mvc.perform(post("/api/__config-test/protected").session(session).cookie(token)
                .header("X-XSRF-TOKEN", "wrong")).andExpect(status().isForbidden());
        mvc.perform(post("/api/__config-test/protected").session(session).cookie(token)
                .header("X-XSRF-TOKEN", token.getValue())).andExpect(status().isOk());
    }

    @Test
    void successfulAuthenticationStrategyChangesSessionIdAndRefreshesCsrf() throws Exception {
        Cookie oldToken = csrfCookie();
        var request = new MockHttpServletRequest();
        var response = new MockHttpServletResponse();
        var session = new MockHttpSession();
        String previousId = session.getId();
        request.setSession(session);
        request.setCookies(oldToken);
        sessionStrategy.onAuthentication(authentication("TEST_CUSTOMER"), request, response);
        assertThat(session.getId()).isNotEqualTo(previousId);
        assertThat(Arrays.stream(response.getCookies())
                .filter(cookie -> cookie.getName().equals("XSRF-TOKEN") && cookie.getMaxAge() != 0)
                .map(Cookie::getValue).toList()).hasSize(1).doesNotContain(oldToken.getValue());
    }

    private Cookie csrfCookie() throws Exception {
        Cookie cookie = mvc.perform(get("/api/actuator/health")).andExpect(status().isOk())
                .andReturn().getResponse().getCookie("XSRF-TOKEN");
        assertThat(cookie).isNotNull();
        return cookie;
    }

    private MockHttpSession session(String authority) {
        var request = new MockHttpServletRequest();
        var response = new MockHttpServletResponse();
        var securityContext = SecurityContextHolder.createEmptyContext();
        securityContext.setAuthentication(authentication(authority));
        contextRepository.saveContext(securityContext, request, response);
        return (MockHttpSession) request.getSession(false);
    }

    private UsernamePasswordAuthenticationToken authentication(String authority) {
        return UsernamePasswordAuthenticationToken.authenticated(
                "configuration-test-user", null, List.of(new SimpleGrantedAuthority(authority)));
    }

    enum TestState { READY, FINISHED }

    @Hidden
    @RestController
    public static class ProbeController {
        @GetMapping("/__config-test/protected")
        public String read() { return "ok"; }

        @PostMapping("/__config-test/protected")
        public String write() { return "ok"; }

        @GetMapping("/__config-test/admin")
        @PreAuthorize("hasAuthority('TEST_ADMIN')")
        public String admin() { return "ok"; }
    }
}
