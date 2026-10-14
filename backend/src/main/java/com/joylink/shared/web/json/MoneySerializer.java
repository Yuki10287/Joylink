package com.joylink.shared.web.json;

import com.fasterxml.jackson.core.JsonGenerator;
import com.fasterxml.jackson.databind.SerializerProvider;
import com.fasterxml.jackson.databind.ser.std.StdScalarSerializer;
import java.io.IOException;
import java.math.BigDecimal;
import java.math.RoundingMode;

/** 用于响应 DTO 的金额字段，不全局改写持久化 JSON 或普通数值。 */
public final class MoneySerializer extends StdScalarSerializer<BigDecimal> {
    public MoneySerializer() { super(BigDecimal.class); }

    @Override
    public void serialize(BigDecimal value, JsonGenerator generator, SerializerProvider provider) throws IOException {
        generator.writeString(value.setScale(2, RoundingMode.UNNECESSARY).toPlainString());
    }
}
