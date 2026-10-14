package com.joylink.shared;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.json.JsonMapper;
import java.util.stream.Stream;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

class PersistenceEnumTests {
    private final JsonMapper json = JsonMapper.builder()
            .enable(DeserializationFeature.FAIL_ON_NUMBERS_FOR_ENUMS).build();

    static Stream<Class<? extends Enum<?>>> enumTypes() {
        return Stream.of(
                com.joylink.account.AccountRole.class,
                com.joylink.order.enums.OrderStatus.class,
                com.joylink.order.enums.PaymentResult.class,
                com.joylink.order.enums.RefundResult.class,
                com.joylink.order.enums.CancelReason.class,
                com.joylink.order.enums.ReceiptSource.class,
                com.joylink.notification.enums.NoticeState.class,
                com.joylink.notification.enums.MailAttemptResult.class,
                com.joylink.shared.audit.enums.ActorKind.class,
                com.joylink.shared.audit.enums.OperationSource.class,
                com.joylink.shared.audit.enums.OperationAction.class,
                com.joylink.shared.audit.enums.EntityType.class,
                com.joylink.shared.audit.enums.OperationResult.class);
    }

    @ParameterizedTest
    @MethodSource("enumTypes")
    void enumNamesRoundTripAndRejectUnknownOrOrdinalValues(Class<? extends Enum<?>> type) throws Exception {
        for (var value : type.getEnumConstants()) {
            assertThat(json.writeValueAsString(value)).isEqualTo("\"" + value.name() + "\"");
            assertThat(json.readValue("\"" + value.name() + "\"", type)).isEqualTo(value);
        }
        assertThatThrownBy(() -> json.readValue("\"UNKNOWN\"", type)).isInstanceOf(java.io.IOException.class);
        assertThatThrownBy(() -> json.readValue("0", type)).isInstanceOf(java.io.IOException.class);
    }
}
