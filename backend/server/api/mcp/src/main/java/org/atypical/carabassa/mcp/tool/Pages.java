package org.atypical.carabassa.mcp.tool;

import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;

/** The page that the agent asks for. */
final class Pages {

    static final String PAGE = "Page number (0-indexed, default 0).";
    static final String SIZE = "Page size (default 20, at most 100).";

    private static final int DEFAULT_SIZE = 20;
    private static final int MAX_SIZE = 100;

    private Pages() {
    }

    static Pageable of(Integer page, Integer size, Sort sort) {
        return PageRequest.of(page == null ? 0 : page, size == null ? DEFAULT_SIZE : Math.min(size, MAX_SIZE), sort);
    }

}
