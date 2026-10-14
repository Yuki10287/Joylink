package com.joylink;

import static org.assertj.core.api.Assertions.*;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.joylink.order.model.OrderStatus;
import com.joylink.shared.config.JsonConfiguration;
import com.joylink.shared.error.ErrorCode;
import com.joylink.shared.web.ApiError;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Set;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.autoconfigure.jackson.JacksonAutoConfiguration;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

class EnumContractTest {
    @Test
    void jsonUsesStableCodesRejectsUnknownAndOrdinalValuesAndRetainsPaymentRetryContext() {
        new ApplicationContextRunner().withConfiguration(AutoConfigurations.of(JacksonAutoConfiguration.class))
                .withUserConfiguration(JsonConfiguration.class).run(context -> {
                    var json = context.getBean(ObjectMapper.class);
                    assertThat(json.writeValueAsString(OrderStatus.PENDING_PAYMENT)).isEqualTo("\"PENDING_PAYMENT\"");
                    assertThat(json.readValue("\"SHIPPED\"", OrderStatus.class)).isEqualTo(OrderStatus.SHIPPED);
                    assertThatThrownBy(() -> json.readValue("\"UNKNOWN\"", OrderStatus.class))
                            .isInstanceOf(com.fasterxml.jackson.databind.JsonMappingException.class);
                    assertThatThrownBy(() -> json.readValue("0", OrderStatus.class))
                            .isInstanceOf(com.fasterxml.jackson.databind.JsonMappingException.class);
                    var error = json.readTree(json.writeValueAsString(new ApiError(
                            ErrorCode.INSUFFICIENT_STOCK, "库存不足", "retry-101")));
                    assertThat(error.path("code").asText()).isEqualTo("INSUFFICIENT_STOCK");
                    assertThat(error.path("requestNo").asText()).isEqualTo("retry-101");
                });
    }

    @Test
    void enumsMatchTheCurrentDatabaseCheckConstraints() throws Exception {
        Path schema = Path.of("../database/schema.sql");
        // The standalone backend Docker context excludes the repository-level database directory.
        org.junit.jupiter.api.Assumptions.assumeTrue(Files.isRegularFile(schema),
                "DDL contract check requires the complete repository; run it before building the standalone image");
        String sql = Files.readString(schema);
        assertCodes(sql, "chk_rental_order_status", OrderStatus.values());
        assertCodes(sql, "chk_user_account_role", com.joylink.account.auth.model.AccountRole.values());
        assertCodes(sql, "chk_user_account_status", com.joylink.account.auth.model.AccountStatus.values());
        assertCodes(sql, "chk_game_shelf_status", com.joylink.catalog.model.ShelfStatus.values());
        assertCodes(sql, "chk_payment_record_type", com.joylink.order.payment.model.PaymentRecordType.values());
        assertCodes(sql, "chk_payment_record_status", com.joylink.order.payment.model.PaymentStatus.values());
        assertCodes(sql, "chk_email_record_type", com.joylink.notification.model.EmailType.values());
        assertCodes(sql, "chk_email_record_status", com.joylink.notification.model.EmailStatus.values());
        assertCodes(sql, "chk_order_status_history_operator", com.joylink.order.model.OperatorType.values());
        assertCodes(sql, "chk_operation_log_type", com.joylink.shared.audit.model.LogType.values());
        assertCodes(sql, "chk_operation_log_result", com.joylink.shared.audit.model.LogResult.values());
    }

    private void assertCodes(String sql, String constraint, Enum<?>[] values) throws Exception {
        int start = sql.indexOf("CONSTRAINT `" + constraint + "`");
        assertThat(start).as(constraint).isNotNegative();
        String section = sql.substring(start).split("(?:CONSTRAINT|ENGINE)", 3)[1];
        var matches = java.util.regex.Pattern.compile("'([A-Z_]+)'").matcher(section);
        Set<String> codes = matches.results().map(match -> match.group(1)).collect(Collectors.toSet());
        Set<String> actual = new java.util.HashSet<>();
        for (Enum<?> value : values) actual.add((String) value.getClass().getMethod("getCode").invoke(value));
        assertThat(actual).as(constraint).isEqualTo(codes);
    }
}
