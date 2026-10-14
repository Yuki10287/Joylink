package com.joylink.shared;

import java.nio.ByteBuffer;
import java.sql.CallableStatement;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.UUID;
import org.apache.ibatis.type.BaseTypeHandler;
import org.apache.ibatis.type.JdbcType;
import org.apache.ibatis.type.MappedJdbcTypes;
import org.apache.ibatis.type.MappedTypes;

/** UUID 按网络字节序保存为 BINARY(16)，等价于 MySQL UUID_TO_BIN(uuid, 0)。 */
@MappedTypes(UUID.class)
@MappedJdbcTypes(value = JdbcType.BINARY, includeNullJdbcType = true)
public class UuidBinaryTypeHandler extends BaseTypeHandler<UUID> {
    @Override
    public void setNonNullParameter(PreparedStatement statement, int index, UUID value, JdbcType jdbcType)
            throws SQLException {
        statement.setBytes(index, ByteBuffer.allocate(16)
                .putLong(value.getMostSignificantBits()).putLong(value.getLeastSignificantBits()).array());
    }

    @Override
    public UUID getNullableResult(ResultSet result, String column) throws SQLException {
        return decode(result.getBytes(column));
    }

    @Override
    public UUID getNullableResult(ResultSet result, int column) throws SQLException {
        return decode(result.getBytes(column));
    }

    @Override
    public UUID getNullableResult(CallableStatement statement, int column) throws SQLException {
        return decode(statement.getBytes(column));
    }

    private static UUID decode(byte[] bytes) throws SQLException {
        if (bytes == null) {
            return null;
        }
        if (bytes.length != 16) {
            throw new SQLException("Expected a 16-byte UUID");
        }
        var buffer = ByteBuffer.wrap(bytes);
        return new UUID(buffer.getLong(), buffer.getLong());
    }
}
