package com.joylink.shared.web.json;

import com.fasterxml.jackson.core.JsonGenerator;
import com.fasterxml.jackson.databind.SerializerProvider;
import com.fasterxml.jackson.databind.ser.std.StdScalarSerializer;
import java.io.IOException;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatterBuilder;
import java.time.temporal.ChronoUnit;

/** 数据库 DATETIME(6) 约定为 UTC；仅在对外 DTO 上显式使用。 */
public final class UtcDateTimeSerializer extends StdScalarSerializer<LocalDateTime> {
    private static final java.time.format.DateTimeFormatter FORMAT = new DateTimeFormatterBuilder().appendInstant(-1).toFormatter();

    public UtcDateTimeSerializer() { super(LocalDateTime.class); }

    @Override
    public void serialize(LocalDateTime value, JsonGenerator generator, SerializerProvider provider) throws IOException {
        generator.writeString(FORMAT.format(value.truncatedTo(ChronoUnit.MICROS).toInstant(ZoneOffset.UTC)));
    }
}
