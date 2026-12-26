package org.atypical.carabassa.core.service.impl;

import org.atypical.carabassa.core.component.indexer.TagInfoIndexer;
import org.atypical.carabassa.core.component.util.LocalizedMessage;
import org.atypical.carabassa.core.exception.EntityExistsException;
import org.atypical.carabassa.core.exception.EntityNotFoundException;
import org.atypical.carabassa.core.model.TagInfo;
import org.atypical.carabassa.core.service.TagInfoService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Optional;

@Service
public class TagInfoServiceImpl implements TagInfoService {

    private static final String NAME_EXISTS_MESSAGE_KEY = "core.taginfo.name_exists";
    private static final String ALIAS_EXISTS_MESSAGE_KEY = "core.taginfo.alias_exists";

    @Autowired
    private TagInfoIndexer tagInfoIndexer;

    @Autowired
    private LocalizedMessage localizedMessage;

    @Override
    @Transactional(rollbackFor = Exception.class)
    public TagInfo create(TagInfo tagInfo) throws EntityExistsException {
        setDefaults(tagInfo);
        checkNotRepeated(tagInfo);
        return tagInfoIndexer.create(tagInfo);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public TagInfo update(Long tagInfoId, TagInfo tagInfo)
            throws EntityNotFoundException, EntityExistsException {
        // one that does not exist is an error before any repeated name
        tagInfoIndexer.findById(tagInfoId);
        tagInfo.setId(tagInfoId);
        setDefaults(tagInfo);
        checkNotRepeated(tagInfo);
        return tagInfoIndexer.update(tagInfo);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void delete(Long tagInfoId) throws EntityNotFoundException {
        tagInfoIndexer.delete(tagInfoId);
    }

    @Override
    public TagInfo findById(Long tagInfoId) throws EntityNotFoundException {
        return tagInfoIndexer.findById(tagInfoId);
    }

    @Override
    public Page<TagInfo> findAll(Pageable pageable) {
        return tagInfoIndexer.findAll(pageable);
    }

    private void setDefaults(TagInfo tagInfo) {
        tagInfo.setInternal(Boolean.TRUE.equals(tagInfo.getInternal()));
        tagInfo.setSortable(Boolean.TRUE.equals(tagInfo.getSortable()));
        tagInfo.setShowInHelp(Boolean.TRUE.equals(tagInfo.getShowInHelp()));
    }

    private void checkNotRepeated(TagInfo tagInfo) {
        if (isAnother(tagInfoIndexer.findByTagName(tagInfo.getTagName()), tagInfo)) {
            throw new EntityExistsException(localizedMessage.getText(NAME_EXISTS_MESSAGE_KEY, tagInfo.getTagName()));
        }
        if (tagInfo.getAlias() != null && isAnother(tagInfoIndexer.findByAlias(tagInfo.getAlias()), tagInfo)) {
            throw new EntityExistsException(localizedMessage.getText(ALIAS_EXISTS_MESSAGE_KEY, tagInfo.getAlias()));
        }
    }

    private boolean isAnother(Optional<TagInfo> found, TagInfo tagInfo) {
        return found.isPresent() && !found.get().getId().equals(tagInfo.getId());
    }
}
