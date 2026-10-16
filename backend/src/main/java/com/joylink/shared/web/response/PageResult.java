package com.joylink.shared.web.response;

import com.baomidou.mybatisplus.core.metadata.IPage;
import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;
import java.util.function.Function;

@Schema(requiredProperties = {"list", "total", "page", "pageSize"})
public record PageResult<T>(List<T> list, long total, long page, long pageSize) {
    private static final long MAX_SAFE_INTEGER = 9_007_199_254_740_991L;

    public PageResult {
        list = List.copyOf(list);
        if (total < 0 || total > MAX_SAFE_INTEGER || page < 1 || page > MAX_SAFE_INTEGER
                || pageSize < 1 || pageSize > MAX_SAFE_INTEGER || list.size() > pageSize) {
            throw new IllegalArgumentException("Invalid pagination metadata");
        }
    }

    /** 显式映射每条记录，避免把持久化实体作为分页响应直接返回。 */
    public static <E, T> PageResult<T> from(IPage<E> source, Function<? super E, T> toDto) {
        return new PageResult<>(source.getRecords().stream().map(toDto).toList(),
                source.getTotal(), source.getCurrent(), source.getSize());
    }
}
