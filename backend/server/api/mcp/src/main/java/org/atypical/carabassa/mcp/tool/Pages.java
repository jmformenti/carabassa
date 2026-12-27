package org.atypical.carabassa.mcp.tool;

import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;

/** The page that the agent asks for. */
final class Pages {

    static final String PAGE = "Page number (0-indexed, default 0).";
    static final String SIZE = "Page size (default 20, at most 100).";
    static final String LONG_SIZE = "Page size (default 50, at most 100).";

    private static final int DEFAULT_SIZE = 20;
    private static final int DEFAULT_LONG_SIZE = 50;
    private static final int MAX_SIZE = 100;

    private Pages() {
    }

    static Pageable of(Integer page, Integer size, Sort sort) {
        return of(page, size, DEFAULT_SIZE, sort);
    }

    /** For the lists of short elements, described with LONG_SIZE. */
    static Pageable ofLong(Integer page, Integer size, Sort sort) {
        return of(page, size, DEFAULT_LONG_SIZE, sort);
    }

    private static Pageable of(Integer page, Integer size, int defaultSize, Sort sort) {
        return PageRequest.of(page == null ? 0 : page, size == null ? defaultSize : Math.min(size, MAX_SIZE), sort);
    }

}
