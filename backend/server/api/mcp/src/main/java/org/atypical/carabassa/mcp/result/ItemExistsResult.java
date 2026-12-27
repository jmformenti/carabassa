package org.atypical.carabassa.mcp.result;

import com.fasterxml.jackson.annotation.JsonInclude;

/** The identifier is only there when the item exists. */
public record ItemExistsResult(boolean exists, @JsonInclude(JsonInclude.Include.NON_NULL) Long itemId) {
}
