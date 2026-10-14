package com.joylink.shared.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.annotation.JsonSerialize;
import com.joylink.shared.error.ErrorCode;
import com.joylink.shared.web.json.MoneySerializer;
import com.joylink.shared.web.response.ApiResponse;
import com.joylink.shared.web.response.ErrorResponse;
import com.joylink.shared.web.response.PageResult;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

class ResponseModelTests {
    @Test
    void requiredNullAndEmptyKeysSurviveJacksonGlobalExclusion() {
        var mapper = new ObjectMapper().setSerializationInclusion(JsonInclude.Include.NON_EMPTY);
        var success = mapper.valueToTree(ApiResponse.ok("request-id"));
        var failure = mapper.valueToTree(new ErrorResponse(ErrorCode.INTERNAL_ERROR, "error", List.of(), "request-id"));
        assertThat(success.has("data") && success.get("data").isNull()).isTrue();
        assertThat(failure.has("data") && failure.get("data").isNull()).isTrue();
        assertThat(failure.has("errors") && failure.get("errors").isArray()).isTrue();
    }

    @Test
    void invalidPaginationCannotSilentlyOverflowJavaScriptOrExposeMutableLists() {
        var entries = new ArrayList<>(List.of("one"));
        var page = new PageResult<>(entries, 1, 1, 20);
        entries.add("two");
        assertThat(page.list()).containsExactly("one");
        assertThatThrownBy(() -> new PageResult<>(List.of(), Long.MAX_VALUE, 1, 20)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new PageResult<>(List.of(), 0, 0, 20)).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void moneySerializationNeverSilentlyRoundsAnInvalidAmount() throws Exception {
        var mapper = new ObjectMapper();
        assertThat(mapper.readTree(mapper.writeValueAsString(new Amount(new BigDecimal("1E+3")))).get("amount").asText())
                .isEqualTo("1000.00");
        assertThatThrownBy(() -> mapper.writeValueAsString(new Amount(new BigDecimal("1.001")))).hasRootCauseInstanceOf(ArithmeticException.class);
    }

    record Amount(@JsonSerialize(using = MoneySerializer.class) BigDecimal amount) {}
}
