package org.atypical.carabassa.core.service.impl;

import org.atypical.carabassa.core.component.indexer.DatasetIndexer;
import org.atypical.carabassa.core.model.IndexedItem;
import org.atypical.carabassa.core.model.Tag;
import org.atypical.carabassa.core.model.User;
import org.atypical.carabassa.core.model.enums.SearchOperator;
import org.atypical.carabassa.core.model.impl.SearchConditionImpl;
import org.atypical.carabassa.core.model.impl.SearchCriteriaImpl;
import org.atypical.carabassa.core.service.UserService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.util.Assert;

@Service
public class UserServiceImpl implements UserService {

    @Autowired
    private DatasetIndexer datasetIndexer;

    @Override
    public Page<IndexedItem> findFavorites(User user, Pageable pageable) {
        Assert.notNull(user, "User can not be null.");
        Assert.hasText(user.getUsername(), "Username can not be blank.");
        // a favorite is a tag with the name of the user
        return datasetIndexer.findItems(new SearchCriteriaImpl(
                new SearchConditionImpl(Tag.FAVORITE_NAME, SearchOperator.EQUAL, user.getUsername())), pageable);
    }

}
