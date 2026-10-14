package com.joylink.shared.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import jakarta.servlet.ServletException;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.concurrent.Callable;
import java.util.concurrent.Executors;
import org.junit.jupiter.api.Test;
import org.slf4j.MDC;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

class RequestIdFilterTests {
    private final RequestIdFilter filter = new RequestIdFilter();

    @Test
    void generatesIdAndRestoresSurroundingMdc() throws Exception {
        var request = new MockHttpServletRequest("GET", "/probe");
        var response = new MockHttpServletResponse();
        request.addHeader(RequestIdFilter.HEADER, "external-id");
        MDC.put(RequestIdFilter.MDC_KEY, "outer-context");
        try {
            filter.doFilter(request, response, (req, res) -> {
                assertThat(MDC.get(RequestIdFilter.MDC_KEY)).isEqualTo(response.getHeader(RequestIdFilter.HEADER));
                assertThat(MDC.get(RequestIdFilter.MDC_KEY)).isNotEqualTo("outer-context").isNotEqualTo("external-id");
            });
            String id = response.getHeader(RequestIdFilter.HEADER);
            assertThat(RequestIdFilter.requestId(request)).isEqualTo(id);
            assertThat(MDC.get(RequestIdFilter.MDC_KEY)).isEqualTo("outer-context");
        } finally {
            MDC.remove(RequestIdFilter.MDC_KEY);
        }
    }

    @Test
    void reusedWorkersDoNotLeakIdsBetweenConcurrentRequests() throws Exception {
        var executor = Executors.newFixedThreadPool(2);
        try {
            var tasks = new ArrayList<Callable<String>>();
            for (int i = 0; i < 12; i++) {
                tasks.add(() -> {
                    assertThat(MDC.get(RequestIdFilter.MDC_KEY)).isNull();
                    var request = new MockHttpServletRequest();
                    var response = new MockHttpServletResponse();
                    filter.doFilter(request, response, (req, res) ->
                            assertThat(MDC.get(RequestIdFilter.MDC_KEY)).isEqualTo(response.getHeader(RequestIdFilter.HEADER)));
                    assertThat(MDC.get(RequestIdFilter.MDC_KEY)).isNull();
                    return response.getHeader(RequestIdFilter.HEADER);
                });
            }
            var ids = new HashSet<String>();
            for (var result : executor.invokeAll(tasks)) ids.add(result.get());
            assertThat(ids).hasSize(12);
        } finally {
            executor.shutdownNow();
        }
    }

    @Test
    void filterFailurePropagatesAndCleansMdcWithoutRewritingResponse() throws Exception {
        var response = new MockHttpServletResponse();
        var failure = new ServletException("simulated filter failure");
        assertThatThrownBy(() -> filter.doFilter(new MockHttpServletRequest("GET", "/probe"), response, (req, res) -> {
            res.getOutputStream().print("partial-output");
            throw failure;
        })).isSameAs(failure);
        assertThat(response.getContentAsString()).isEqualTo("partial-output");
        assertThat(response.getStatus()).isEqualTo(200);
        assertThat(MDC.get(RequestIdFilter.MDC_KEY)).isNull();
    }
}
