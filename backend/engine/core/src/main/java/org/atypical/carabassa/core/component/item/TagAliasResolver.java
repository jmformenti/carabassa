package org.atypical.carabassa.core.component.item;

import java.util.Set;

import org.atypical.carabassa.core.component.indexer.TagInfoIndexer;
import org.atypical.carabassa.core.model.SearchCondition;
import org.atypical.carabassa.core.model.SearchCriteria;
import org.atypical.carabassa.core.model.TagInfo;
import org.atypical.carabassa.core.model.impl.SearchConditionImpl;
import org.atypical.carabassa.core.model.impl.SearchCriteriaImpl;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

/**
 * Changes the aliases of the tags for their names.
 */
@Component
public class TagAliasResolver {

    private static final String MISSING_TAG = "missing_tag";

    /** Words of a search that are not the name of a tag, even when they are also an alias. */
    private static final Set<String> RESERVED_WORDS = Set.of("id", "type", "on", "from", "to", MISSING_TAG);

    @Autowired
    private TagInfoIndexer tagInfoIndexer;

    /** The name of a tag from its name or its alias, written in the same case. */
    public String resolve(String nameOrAlias) {
        if (nameOrAlias == null) {
            return null;
        }
        return tagInfoIndexer.findByAlias(nameOrAlias).map(TagInfo::getTagName).orElse(nameOrAlias);
    }

    /** The same search with the names of the tags. The exact alias goes first, and then the one in another case. */
    public SearchCriteria resolve(SearchCriteria searchCriteria) {
        if (searchCriteria == null) {
            return null;
        }
        SearchCriteriaImpl resolvedCriteria = new SearchCriteriaImpl();
        searchCriteria.getConditions().forEach(condition -> resolvedCriteria.add(resolve(condition)));
        return resolvedCriteria;
    }

    private SearchCondition resolve(SearchCondition condition) {
        String key = condition.getKey();
        Object value = condition.getValue();
        if (condition.getOperation() == null || key == null) {
            // only a text, without the name of a tag
            return condition;
        } else if (MISSING_TAG.equals(key) && value != null) {
            return new SearchConditionImpl(key, condition.getOperation(), resolveIgnoringCase(value.toString()));
        } else if (RESERVED_WORDS.contains(key)) {
            return condition;
        }
        return new SearchConditionImpl(resolveIgnoringCase(key), condition.getOperation(), value);
    }

    private String resolveIgnoringCase(String nameOrAlias) {
        return tagInfoIndexer.findByAlias(nameOrAlias)
                .or(() -> tagInfoIndexer.findByAliasIgnoreCase(nameOrAlias))
                .map(TagInfo::getTagName).orElse(nameOrAlias);
    }

}
