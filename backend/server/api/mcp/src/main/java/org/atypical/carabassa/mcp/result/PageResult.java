package org.atypical.carabassa.mcp.result;

import java.util.List;
import java.util.function.Function;

import org.springframework.data.domain.Page;

public record PageResult<T>(List<T> items, int page, int size, long total) {

    public static <S, T> PageResult<T> of(Page<S> page, Function<S, T> toResult) {
        return new PageResult<>(page.getContent().stream().map(toResult).toList(), page.getNumber(), page.getSize(),
                page.getTotalElements());
    }

}
