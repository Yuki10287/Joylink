package com.joylink.shared.web;

import com.joylink.notification.service.ShipmentNoticeService;
import com.joylink.order.service.OrderStatisticsService;
import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.joylink.account.mapper.AccountMapper;
import com.joylink.account.service.AddressService;
import com.joylink.catalog.service.CatalogService;
import com.joylink.catalog.service.InventoryService;
import com.joylink.order.service.CartService;
import com.joylink.order.service.OrderService;
import com.joylink.shared.audit.OperationLogService;
import jakarta.servlet.DispatcherType;
import jakarta.servlet.Filter;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.core.Ordered;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = {"spring.config.import="})
@ActiveProfiles("test")
@Import(ErrorDispatchIntegrationTests.FailureConfiguration.class)
@MockitoBean(types = {ShipmentNoticeService.class,
        OrderStatisticsService.class, AddressService.class, CatalogService.class, InventoryService.class, OperationLogService.class,
        CartService.class, OrderService.class})
class ErrorDispatchIntegrationTests {
    @MockitoBean AccountMapper accounts;
    private static final String FAILURE_MESSAGE = "simulated filter failure";
    @LocalServerPort int port;
    @Autowired ObjectMapper mapper;
    private final HttpClient client = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build();

    @Test
    void containerErrorsUseBootDefaultsWithoutChangingStatus() throws Exception {
        var response = client.send(request("/status").GET().build(), HttpResponse.BodyHandlers.ofString());
        assertThat(response.statusCode()).isEqualTo(404);
        var json = mapper.readTree(response.body());
        assertThat(json.get("status").asInt()).isEqualTo(404);
        assertThat(json.has("code")).isFalse();
        assertThat(response.body()).doesNotContain(FAILURE_MESSAGE, "exception", "trace");
    }

    @Test
    void unexpectedFilterFailureUsesBootDefaults() throws Exception {
        var response = client.send(request("/throw").GET().build(), HttpResponse.BodyHandlers.ofString());
        assertThat(response.statusCode()).isEqualTo(500);
        var json = mapper.readTree(response.body());
        assertThat(json.get("status").asInt()).isEqualTo(500);
        assertThat(json.has("code")).isFalse();
        assertThat(response.body()).doesNotContain(FAILURE_MESSAGE, "exception", "trace");
    }

    private HttpRequest.Builder request(String path) {
        return HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + "/api/__container-test" + path))
                .timeout(Duration.ofSeconds(5)).header("Accept", "application/json");
    }

    @TestConfiguration(proxyBeanMethods = false)
    static class FailureConfiguration {
        @Bean
        FilterRegistrationBean<Filter> simulatedContainerFailure() {
            Filter filter = (req, res, chain) -> {
                var request = (HttpServletRequest) req;
                var response = (HttpServletResponse) res;
                if (!request.getRequestURI().startsWith("/api/__container-test/")) {
                    chain.doFilter(req, res);
                    return;
                }
                if (request.getRequestURI().endsWith("/throw")) throw new ServletException(FAILURE_MESSAGE);
                response.sendError(404, FAILURE_MESSAGE);
            };
            var registration = new FilterRegistrationBean<>(filter);
            registration.setOrder(Ordered.HIGHEST_PRECEDENCE + 20);
            registration.setDispatcherTypes(DispatcherType.REQUEST);
            return registration;
        }
    }
}
