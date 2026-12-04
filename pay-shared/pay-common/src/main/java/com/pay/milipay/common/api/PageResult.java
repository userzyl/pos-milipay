package com.pay.milipay.common.api;

import java.util.List;
import java.util.Objects;

/**
 * 固定分页结构 {@code {list,total,has_more}}。
 *
 * <p>page_size 口径 1–100 由请求层校验；本类型只承载结果。</p>
 */
public record PageResult<T>(List<T> list, long total, boolean hasMore) {

    public static final int DEFAULT_PAGE_SIZE = 20;
    public static final int MAX_PAGE_SIZE = 100;

    public PageResult {
        list = list == null ? List.of() : List.copyOf(list);
        if (total < 0) {
            throw new IllegalArgumentException("total must not be negative");
        }
    }

    public static <T> PageResult<T> of(List<T> list, long total, boolean hasMore) {
        Objects.requireNonNull(list, "list");
        return new PageResult<>(list, total, hasMore);
    }

    public static void validatePageSize(int pageSize) {
        if (pageSize < 1 || pageSize > MAX_PAGE_SIZE) {
            throw new IllegalArgumentException("page_size must be between 1 and " + MAX_PAGE_SIZE);
        }
    }
}
