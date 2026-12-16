package com.pay.milipay.common.api;

import java.util.List;
import java.util.Objects;

/**
 * 固定分页结构 {@code {list,total,has_more,has_next}}。
 *
 * <p>page_size 口径：默认 20、上限 200，超限截断不报错（§3.12.1）。
 * {@code hasNext} 与 {@code hasMore} 同义，保留 hasMore 兼容旧前端。</p>
 */
public record PageResult<T>(List<T> list, long total, boolean hasMore, boolean hasNext) {

    public static final int DEFAULT_PAGE_SIZE = 20;
    /** 单页上限 200（§3.12.1：默认 20、上限 200，超限截断不报错）。 */
    public static final int MAX_PAGE_SIZE = 200;

    /** 兼容旧三参构造：hasNext 与 hasMore 同义。 */
    public PageResult(List<T> list, long total, boolean hasMore) {
        this(list, total, hasMore, hasMore);
    }

    /** page_size 归一：小于 1 用默认值，超过上限截到 200。 */
    public static int normalizePageSize(int pageSize) {
        if (pageSize < 1) {
            return DEFAULT_PAGE_SIZE;
        }
        return Math.min(pageSize, MAX_PAGE_SIZE);
    }

    /** page 归一：小于 1 视为第 1 页。 */
    public static int normalizePage(int page) {
        return Math.max(1, page);
    }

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
