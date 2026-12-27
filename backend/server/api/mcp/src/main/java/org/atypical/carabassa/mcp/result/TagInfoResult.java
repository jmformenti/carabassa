package org.atypical.carabassa.mcp.result;

import org.atypical.carabassa.core.model.TagInfo;
import org.atypical.carabassa.core.model.enums.ValueType;

public record TagInfoResult(Long id, String tagName, String description, String alias, Boolean internal,
        Boolean sortable, Boolean showInHelp, ValueType type) {

    public static TagInfoResult of(TagInfo tagInfo) {
        return new TagInfoResult(tagInfo.getId(), tagInfo.getTagName(), tagInfo.getDescription(), tagInfo.getAlias(),
                tagInfo.getInternal(), tagInfo.getSortable(), tagInfo.getShowInHelp(), tagInfo.getType());
    }

}
