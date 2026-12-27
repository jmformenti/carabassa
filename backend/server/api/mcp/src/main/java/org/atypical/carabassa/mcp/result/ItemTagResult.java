package org.atypical.carabassa.mcp.result;

import org.atypical.carabassa.core.model.ItemTagInfo;
import org.atypical.carabassa.core.model.Tag;

public record ItemTagResult(Long itemId, Long tagId, String tagName, Object tagValue) {

    public static ItemTagResult of(ItemTagInfo itemTag) {
        Tag tag = itemTag.getTag();
        return new ItemTagResult(itemTag.getItemId(), tag.getId(), tag.getName(), tag.getValue());
    }

}
