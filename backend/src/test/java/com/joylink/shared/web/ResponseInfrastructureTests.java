package com.joylink.shared.web;

import com.joylink.notification.service.ShipmentNoticeService;
import com.joylink.order.service.OrderStatisticsService;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.head;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.annotation.JsonSerialize;
import com.fasterxml.jackson.databind.ser.std.ToStringSerializer;
import com.joylink.account.mapper.AccountMapper;
import com.joylink.account.service.AddressService;
import com.joylink.catalog.service.CatalogService;
import com.joylink.catalog.service.InventoryService;
import com.joylink.order.service.CartService;
import com.joylink.order.service.OrderService;
import com.joylink.shared.audit.OperationLogService;
import com.joylink.shared.config.MockMvcContextConfiguration;
import com.joylink.shared.error.BusinessException;
import com.joylink.shared.error.ErrorCode;
import com.joylink.shared.web.json.MoneySerializer;
import com.joylink.shared.web.response.ApiResponse;
import com.joylink.shared.web.response.PageResult;
import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.ConstraintViolationException;
import jakarta.validation.Valid;
import jakarta.validation.Validator;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.slf4j.MDC;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.authentication.AuthenticationCredentialsNotFoundException;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.InsufficientAuthenticationException;
import org.springframework.security.authentication.ProviderNotFoundException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.context.SecurityContextRepository;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.CannotCreateTransactionException;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.server.ResponseStatusException;
import io.swagger.v3.oas.annotations.Hidden;

@SpringBootTest(properties = {"spring.config.import="})
@ActiveProfiles("test")
@AutoConfigureMockMvc
@Import({ResponseInfrastructureTests.ProbeController.class, MockMvcContextConfiguration.class})
@ExtendWith(OutputCaptureExtension.class)
@MockitoBean(types = {ShipmentNoticeService.class, com.joylink.notification.MailApiClient.class,
        OrderStatisticsService.class, AddressService.class, CatalogService.class, InventoryService.class, OperationLogService.class,
        CartService.class, OrderService.class})
class ResponseInfrastructureTests {
    @MockitoBean AccountMapper accounts;
    private static final String ROOT = "/__response-test";
    private static final String API_ROOT = "/api" + ROOT;
    private static final String PRIVATE_VALUE = "synthetic-private-input";
    @Autowired MockMvc mvc;
    @Autowired ObjectMapper mapper;
    @Autowired SecurityContextRepository contexts;

    @Test
    void successUsesTypedDataAndOneServerGeneratedRequestId() throws Exception {
        var response = mvc.perform(get(API_ROOT + "/success").session(session("ROLE_CUSTOMER"))
                        .header(RequestIdFilter.HEADER, "untrusted-client-id"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.code").value("SUCCESS"))
                .andExpect(jsonPath("$.message").value("请求成功"))
                .andExpect(jsonPath("$.errors").doesNotExist())
                .andExpect(header().string("Cache-Control", org.hamcrest.Matchers.containsString("no-store")))
                .andReturn().getResponse();
        var json = mapper.readTree(response.getContentAsByteArray());
        String id = response.getHeader(RequestIdFilter.HEADER);
        assertThat(UUID.fromString(id).toString()).isEqualTo(id);
        assertThat(json.get("requestId").asText()).isEqualTo(id);
        assertThat(json.get("data").get("logRequestId").asText()).isEqualTo(id);
        assertThat(MDC.get(RequestIdFilter.MDC_KEY)).isNull();
        assertThat(json.properties()).hasSize(4);
    }

    @Test
    void emptyOperationsReturnJsonNullInsteadOf204AndRequestsGetDistinctIds() throws Exception {
        var first = mvc.perform(get(API_ROOT + "/empty").session(session("ROLE_CUSTOMER")))
                .andExpect(status().isOk()).andReturn().getResponse();
        var second = mvc.perform(get(API_ROOT + "/empty").session(session("ROLE_CUSTOMER")))
                .andExpect(status().isOk()).andReturn().getResponse();
        var json = mapper.readTree(first.getContentAsByteArray());
        assertThat(json.has("data")).isTrue();
        assertThat(json.get("data").isNull()).isTrue();
        assertThat(first.getHeader(RequestIdFilter.HEADER)).isNotEqualTo(second.getHeader(RequestIdFilter.HEADER));
    }

    @Test
    void emptyPageKeepsRequestedPageAndCountsRemainJsonNumbers() throws Exception {
        mvc.perform(get(API_ROOT + "/page").session(session("ROLE_CUSTOMER")))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.list").isEmpty())
                .andExpect(jsonPath("$.data.page").value(8))
                .andExpect(jsonPath("$.data.total").value(3))
                .andExpect(jsonPath("$.data.pageSize").value(20))
                .andExpect(jsonPath("$.data.records").doesNotExist());
    }

    @Test
    void dtoSerializersPreserveIdentifierMoneyAndBeijingMicroseconds() throws Exception {
        mvc.perform(get(API_ROOT + "/values").session(session("ROLE_CUSTOMER")))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.id").value("9007199254740993"))
                .andExpect(jsonPath("$.data.amount").value("100.00"))
                .andExpect(jsonPath("$.data.time").value("2026-10-14T08:30:00.123456"));
        // DTO 注解没有把所有 long（例如分页计数）、BigDecimal 或持久化时间改成字符串。
        assertThat(mapper.readTree(mapper.writeValueAsString(Map.of("count", 10L, "amount", new BigDecimal("1.23"))))
                .get("count").isIntegralNumber()).isTrue();
    }

    @Test
    void healthOpenApiRawTextAndBinaryAreNotWrapped() throws Exception {
        mvc.perform(get("/api/actuator/health")).andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("UP")).andExpect(jsonPath("$.code").doesNotExist());
        mvc.perform(get("/api/v3/api-docs")).andExpect(status().isOk())
                .andExpect(jsonPath("$.openapi").exists()).andExpect(jsonPath("$.code").doesNotExist());
        mvc.perform(get(API_ROOT + "/raw").session(session("ROLE_CUSTOMER")))
                .andExpect(status().isOk()).andExpect(content().string("raw"));
        mvc.perform(get(API_ROOT + "/binary").session(session("ROLE_CUSTOMER")))
                .andExpect(status().isOk()).andExpect(content().bytes(new byte[] {1, 2, 3}));
    }

    @Test
    void authenticationAndMethodAuthorizationUseSameContract() throws Exception {
        assertError(get(API_ROOT + "/success"), 401, "AUTHENTICATION_REQUIRED");
        assertError(get(API_ROOT + "/admin").session(session("ROLE_CUSTOMER")), 403, "ACCESS_DENIED");
        mvc.perform(get(API_ROOT + "/admin").session(session("ROLE_ADMIN"))).andExpect(status().isOk());
    }

    @ParameterizedTest
    @ValueSource(strings = {"/missing-authentication", "/insufficient-authentication"})
    void authenticationStateExceptionsReachTheSecurityEntryPoint(String path) throws Exception {
        assertError(get(API_ROOT + path).session(session("ROLE_CUSTOMER")), 401, "AUTHENTICATION_REQUIRED");
    }

    @Test
    void missingAndWrongCsrfTokensHaveTheirOwnCodeEvenForAnonymousRequests() throws Exception {
        assertError(post(API_ROOT + "/input"), 403, "CSRF_TOKEN_INVALID");
        assertError(post(API_ROOT + "/input").session(session("ROLE_CUSTOMER")), 403, "CSRF_TOKEN_INVALID");
        Cookie token = csrf();
        assertError(post(API_ROOT + "/input").session(session("ROLE_CUSTOMER"))
                .cookie(token).header("X-XSRF-TOKEN", PRIVATE_VALUE), 403, "CSRF_TOKEN_INVALID");
    }

    @Test
    void controlledBusinessErrorsDoNotInvalidateAnExistingSession() throws Exception {
        var session = session("ROLE_CUSTOMER");
        assertError(get(API_ROOT + "/business").session(session), 409, "USERNAME_ALREADY_EXISTS");
        assertError(get(API_ROOT + "/old-password").session(session), 400, "CURRENT_PASSWORD_INCORRECT");
        assertError(get(API_ROOT + "/bad-credentials").session(session), 401, "INVALID_CREDENTIALS");
        mvc.perform(get(API_ROOT + "/success").session(session)).andExpect(status().isOk());
    }

    @Test
    void fieldValidationUsesDtoNamesAndAnnotationMessages() throws Exception {
        JsonNode json = assertError(jsonPost("/input", """
                {"displayName":"ab","email":"synthetic-private-input","state":"READY","quantity":0}
                """), 400, "VALIDATION_FAILED");
        assertThat(json.get("errors").findValuesAsText("field")).containsExactlyInAnyOrder("displayName", "email", "quantity");
        assertThat(json.get("errors").findValues("code")).isEmpty();
        assertThat(json.get("errors").findValuesAsText("message"))
                .containsExactlyInAnyOrder("名称长度应为 3～30 个字符", "邮箱格式不正确", "数量不能小于 1");
        assertThat(json.toString()).doesNotContain(PRIVATE_VALUE, "rejectedValue");
    }

    @Test
    void validDtoPassesValidation() throws Exception {
        mvc.perform(jsonPost("/input", """
                {"displayName":"valid","email":"a@example.invalid","state":"READY","quantity":1}
                """)).andExpect(status().isOk()).andExpect(jsonPath("$.code").value("SUCCESS"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"unknown", "number", "numeric-enum"})
    void unreadableFieldsUseInvalidRequestWithoutFieldDetails(String kind) throws Exception {
        String state = kind.equals("numeric-enum") ? "0" : kind.equals("unknown") ? "\"synthetic-private-input\"" : "\"READY\"";
        String quantity = kind.equals("number") ? "\"synthetic-private-input\"" : "1";
        JsonNode json = assertError(jsonPost("/input", "{\"displayName\":\"valid\",\"email\":\"a@example.invalid\",\"state\":"
                + state + ",\"quantity\":" + quantity + "}"), 400, "INVALID_REQUEST");
        assertThat(json.get("errors")).isEmpty();
        assertThat(json.toString()).doesNotContain(PRIVATE_VALUE, "com.joylink", "Cannot deserialize");
    }

    @Test
    void malformedOrMissingWholeBodyDoesNotInventFieldDetails() throws Exception {
        assertError(jsonPost("/input", "{broken"), 400, "INVALID_REQUEST");
        assertError(jsonPost("/input", ""), 400, "INVALID_REQUEST");
    }

    @Test
    void nestedDtoValidationUsesThePathProvidedBySpring() throws Exception {
        JsonNode nested = assertError(jsonPost("/nested", "{\"items\":[{\"label\":\"x\"}]}"), 400, "VALIDATION_FAILED");
        assertThat(nested.get("errors").get(0).get("field").asText()).isEqualTo("items[0].label");
        assertThat(nested.get("errors").get(0).get("message").asText()).isEqualTo("子项名称至少包含 3 个字符");
    }

    @Test
    void queryDtoValidationHandlesMissingValuesRangeAndBindingFailures() throws Exception {
        for (String value : List.of("0", PRIVATE_VALUE)) {
            var json = assertError(get(API_ROOT + "/query").param("page", value)
                    .session(session("ROLE_CUSTOMER")), 400, "VALIDATION_FAILED");
            assertThat(json.get("errors").get(0).get("field").asText()).isEqualTo("page");
            assertThat(json.get("errors").get(0).get("message").asText())
                    .isEqualTo(value.equals("0") ? "页码不能小于 1" : "字段类型不正确");
        }
        var missing = assertError(get(API_ROOT + "/query").session(session("ROLE_CUSTOMER")), 400, "VALIDATION_FAILED");
        assertThat(missing.get("errors").get(0).get("message").asText()).isEqualTo("请填写页码");
        assertError(get(API_ROOT + "/header").session(session("ROLE_CUSTOMER")), 400, "INVALID_REQUEST");
        assertError(get(API_ROOT + "/parameter").session(session("ROLE_CUSTOMER")), 400, "INVALID_REQUEST");
        assertError(get(API_ROOT + "/parameter").param("page", PRIVATE_VALUE)
                .session(session("ROLE_CUSTOMER")), 400, "INVALID_REQUEST");
        mvc.perform(get(API_ROOT + "/query").param("page", "1").session(session("ROLE_CUSTOMER")))
                .andExpect(status().isOk());
    }

    @Test
    void mvcErrorsKeepStatusAndRequiredHeaders() throws Exception {
        assertError(get(API_ROOT + "/missing").session(session("ROLE_CUSTOMER")), 404, "RESOURCE_NOT_FOUND");
        Cookie token = csrf();
        mvc.perform(post(API_ROOT + "/success").session(session("ROLE_CUSTOMER"))
                        .cookie(token).header("X-XSRF-TOKEN", token.getValue()))
                .andExpect(status().isMethodNotAllowed()).andExpect(jsonPath("$.code").value("METHOD_NOT_ALLOWED"))
                .andExpect(header().string("Allow", org.hamcrest.Matchers.containsString("GET")));
        assertError(post(API_ROOT + "/input").session(session("ROLE_CUSTOMER"))
                .cookie(token).header("X-XSRF-TOKEN", token.getValue()).contentType(MediaType.TEXT_PLAIN)
                .content(PRIVATE_VALUE), 415, "UNSUPPORTED_MEDIA_TYPE");
        assertError(get(API_ROOT + "/too-large").session(session("ROLE_CUSTOMER")), 413, "REQUEST_TOO_LARGE");
        mvc.perform(get(API_ROOT + "/success").session(session("ROLE_CUSTOMER")).accept(MediaType.APPLICATION_XML))
                .andExpect(status().isNotAcceptable()).andExpect(content().string(""));
        mvc.perform(get(API_ROOT + "/framework-error").session(session("ROLE_CUSTOMER")))
                .andExpect(status().is(422)).andExpect(jsonPath("$.status").value(422))
                .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.code").doesNotExist())
                .andExpect(header().string("Retry-After", "12"));
    }

    @Test
    void headErrorsHaveNoBody() throws Exception {
        mvc.perform(head(API_ROOT + "/admin").session(session("ROLE_CUSTOMER")))
                .andExpect(status().isForbidden()).andExpect(content().string(""));
        mvc.perform(head(API_ROOT + "/success"))
                .andExpect(status().isUnauthorized()).andExpect(content().string(""));
    }

    @Test
    void securityRejectionsAlwaysUseJson() throws Exception {
        mvc.perform(get(API_ROOT + "/success").accept(MediaType.TEXT_HTML))
                .andExpect(status().isUnauthorized()).andExpect(content().contentType(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.code").value("AUTHENTICATION_REQUIRED"));
    }

    @Test
    void internalFailuresAndDatabaseConstraintsNeverMasqueradeAsUserMistakes(CapturedOutput output) throws Exception {
        for (String path : List.of("/unexpected", "/unknown-constraint", "/return-validation", "/unconfigured-auth",
                "/internal-constraint", "/database-failure", "/transaction-failure")) {
            assertError(get(API_ROOT + path).session(session("ROLE_CUSTOMER")), 500, "INTERNAL_ERROR");
        }
        assertThat(output.getAll()).doesNotContain(PRIVATE_VALUE);
        assertThat(output.getAll()).contains("Request failed requestId=");
    }

    private JsonNode assertError(MockHttpServletRequestBuilder request, int status, String code) throws Exception {
        var response = mvc.perform(request).andExpect(status().is(status))
                .andExpect(jsonPath("$.code").value(code))
                .andExpect(header().string("Cache-Control", org.hamcrest.Matchers.containsString("no-store")))
                .andReturn().getResponse();
        var json = mapper.readTree(response.getContentAsByteArray());
        assertThat(json.properties()).hasSize(5);
        assertThat(json.has("data")).isTrue();
        assertThat(json.get("data").isNull()).isTrue();
        assertThat(json.get("errors").isArray()).isTrue();
        if (!code.equals("VALIDATION_FAILED")) assertThat(json.get("errors")).isEmpty();
        assertThat(json.get("requestId").asText()).isEqualTo(response.getHeader(RequestIdFilter.HEADER));
        assertThat(json.toString()).doesNotContain(PRIVATE_VALUE, "stackTrace", "exception");
        assertThat(MDC.get(RequestIdFilter.MDC_KEY)).isNull();
        return json;
    }

    private MockHttpServletRequestBuilder jsonPost(String path, String body) throws Exception {
        var token = csrf();
        return post(API_ROOT + path).session(session("ROLE_CUSTOMER")).cookie(token)
                .header("X-XSRF-TOKEN", token.getValue()).contentType(MediaType.APPLICATION_JSON).content(body);
    }

    private Cookie csrf() throws Exception {
        return mvc.perform(get("/api/actuator/health")).andReturn().getResponse().getCookie("XSRF-TOKEN");
    }

    private MockHttpSession session(String authority) {
        var request = new MockHttpServletRequest();
        var response = new MockHttpServletResponse();
        var context = SecurityContextHolder.createEmptyContext();
        context.setAuthentication(UsernamePasswordAuthenticationToken.authenticated("response-test-user", null,
                List.of(new SimpleGrantedAuthority(authority))));
        contexts.saveContext(context, request, response);
        return (MockHttpSession) request.getSession(false);
    }

    enum State { READY }
    public record Fields(@NotBlank(message = "请填写名称") @Size(min = 3, max = 30, message = "名称长度应为 3～30 个字符") String displayName,
            @Email(message = "邮箱格式不正确") String email, @NotNull(message = "请选择状态") State state,
            @Min(value = 1, message = "数量不能小于 1") int quantity) {}
    public record Child(@Size(min = 3, message = "子项名称至少包含 3 个字符") String label) {}
    public record Nested(@Valid List<Child> items) {}
    public record Query(@NotNull(message = "请填写页码") @Min(value = 1, message = "页码不能小于 1") Integer page) {}
    public record Values(@JsonSerialize(using = ToStringSerializer.class) Long id,
            @JsonSerialize(using = MoneySerializer.class) BigDecimal amount, LocalDateTime time) {}
    public record InternalInvariant(@Min(1) int internalCount) {}

    @Hidden
    @RestController
    @RequiredArgsConstructor
    public static class ProbeController {
        private final Validator validator;

        @GetMapping(ROOT + "/success")
        public ApiResponse<?> success(HttpServletRequest request) {
            return ApiResponse.ok(Map.of("logRequestId", MDC.get(RequestIdFilter.MDC_KEY)), RequestIdFilter.requestId(request));
        }

        @GetMapping(ROOT + "/empty")
        public ApiResponse<Void> empty(HttpServletRequest request) { return ApiResponse.ok(RequestIdFilter.requestId(request)); }

        @GetMapping(ROOT + "/page")
        public ApiResponse<?> page(HttpServletRequest request) {
            return ApiResponse.ok(PageResult.from(new Page<String>(8, 20, 3), value -> Map.of("name", value)), RequestIdFilter.requestId(request));
        }

        @GetMapping(ROOT + "/values")
        public ApiResponse<?> values(HttpServletRequest request) {
            return ApiResponse.ok(new Values(9007199254740993L, new BigDecimal("100"),
                    LocalDateTime.parse("2026-10-14T08:30:00.123456")), RequestIdFilter.requestId(request));
        }

        @GetMapping(ROOT + "/raw") public String raw() { return "raw"; }
        @GetMapping(ROOT + "/binary") public ResponseEntity<byte[]> binary() {
            return ResponseEntity.ok().contentType(MediaType.APPLICATION_OCTET_STREAM).body(new byte[] {1, 2, 3});
        }
        @GetMapping(ROOT + "/admin") @PreAuthorize("hasRole('ADMIN')")
        public ApiResponse<Void> admin(HttpServletRequest request) { return ApiResponse.ok(RequestIdFilter.requestId(request)); }
        @PostMapping(value = ROOT + "/input", consumes = MediaType.APPLICATION_JSON_VALUE)
        public ApiResponse<Void> input(@Valid @RequestBody Fields fields, HttpServletRequest request) {
            return ApiResponse.ok(RequestIdFilter.requestId(request));
        }
        @PostMapping(ROOT + "/nested")
        public ApiResponse<Void> nested(@Valid @RequestBody Nested fields, HttpServletRequest request) {
            return ApiResponse.ok(RequestIdFilter.requestId(request));
        }
        @GetMapping(ROOT + "/query")
        public ApiResponse<Void> query(@Valid @ModelAttribute Query query, HttpServletRequest request) {
            return ApiResponse.ok(RequestIdFilter.requestId(request));
        }
        @GetMapping(ROOT + "/parameter")
        public ApiResponse<Void> parameter(@RequestParam("page") int page, HttpServletRequest request) {
            return ApiResponse.ok(RequestIdFilter.requestId(request));
        }
        @GetMapping(ROOT + "/header")
        public ApiResponse<Void> header(@RequestHeader("X-Test-Input") String value, HttpServletRequest request) {
            return ApiResponse.ok(RequestIdFilter.requestId(request));
        }
        @GetMapping(ROOT + "/internal-constraint")
        public void invariant() { throw new ConstraintViolationException(validator.validate(new InternalInvariant(0))); }
        @GetMapping(ROOT + "/business") public void business() { throw new BusinessException(ErrorCode.USERNAME_ALREADY_EXISTS); }
        @GetMapping(ROOT + "/old-password") public void password() { throw new BusinessException(ErrorCode.CURRENT_PASSWORD_INCORRECT); }
        @GetMapping(ROOT + "/bad-credentials") public void credentials() { throw new BadCredentialsException(PRIVATE_VALUE); }
        @GetMapping(ROOT + "/missing-authentication") public void missingAuthentication() {
            throw new AuthenticationCredentialsNotFoundException(PRIVATE_VALUE);
        }
        @GetMapping(ROOT + "/insufficient-authentication") public void insufficientAuthentication() {
            throw new InsufficientAuthenticationException(PRIVATE_VALUE);
        }
        @GetMapping(ROOT + "/unconfigured-auth") public void authProvider() { throw new ProviderNotFoundException(PRIVATE_VALUE); }
        @GetMapping(ROOT + "/unexpected") public void unexpected() { throw new IllegalStateException(PRIVATE_VALUE); }
        @GetMapping(ROOT + "/unknown-constraint") public void constraint() { throw new DuplicateKeyException(PRIVATE_VALUE); }
        @GetMapping(ROOT + "/database-failure") public void databaseFailure() { throw new DataAccessResourceFailureException(PRIVATE_VALUE); }
        @GetMapping(ROOT + "/transaction-failure") public void transactionFailure() { throw new CannotCreateTransactionException(PRIVATE_VALUE); }
        @GetMapping(ROOT + "/too-large") public void tooLarge() { throw new MaxUploadSizeExceededException(1024); }
        @GetMapping(ROOT + "/return-validation") @Min(1) public int invalidReturn() { return 0; }
        @GetMapping(ROOT + "/framework-error") public void frameworkError() {
            var failure = new ResponseStatusException(HttpStatus.UNPROCESSABLE_ENTITY) {
                @Override public org.springframework.http.HttpHeaders getHeaders() {
                    var headers = new org.springframework.http.HttpHeaders();
                    headers.set("Retry-After", "12");
                    return headers;
                }
            };
            throw failure;
        }
    }
}
