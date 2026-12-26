package org.atypical.carabassa.indexer.rdbms.component;

import org.atypical.carabassa.core.component.indexer.TagInfoIndexer;
import org.atypical.carabassa.core.component.util.LocalizedMessage;
import org.atypical.carabassa.core.exception.EntityNotFoundException;
import org.atypical.carabassa.core.model.TagInfo;
import org.atypical.carabassa.indexer.rdbms.entity.TagInfoEntity;
import org.atypical.carabassa.indexer.rdbms.repository.TagInfoRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Component;

import java.util.Optional;

@Component
public class TagInfoDbIndexer implements TagInfoIndexer {

    private static final String TAG_INFO_ID_NOT_FOUND_MESSAGE_KEY = "db.indexer.taginfo.id_not_found";

    @Autowired
    private TagInfoRepository tagInfoRepository;

    @Autowired
    private LocalizedMessage localizedMessage;

    @Override
    public TagInfo create(TagInfo tagInfo) {
        return tagInfoRepository.save(new TagInfoEntity(tagInfo));
    }

    @Override
    public TagInfo update(TagInfo tagInfo) {
        TagInfo existing = findById(tagInfo.getId());
        existing.setTagName(tagInfo.getTagName());
        existing.setType(tagInfo.getType());
        existing.setDescription(tagInfo.getDescription());
        existing.setAlias(tagInfo.getAlias());
        existing.setInternal(tagInfo.getInternal());
        existing.setSortable(tagInfo.getSortable());
        existing.setShowInHelp(tagInfo.getShowInHelp());
        return existing;
    }

    @Override
    public void delete(Long tagInfoId) {
        findById(tagInfoId);
        tagInfoRepository.deleteById(tagInfoId);
    }

    @Override
    public TagInfo findById(Long tagInfoId) {
        return tagInfoRepository.findById(tagInfoId)
                .orElseThrow(() -> new EntityNotFoundException(
                        localizedMessage.getText(TAG_INFO_ID_NOT_FOUND_MESSAGE_KEY, tagInfoId)));
    }

    @Override
    public Page<TagInfo> findAll(Pageable pageable) {
        return tagInfoRepository.findAll(pageable).map(tagInfo -> tagInfo);
    }

    @Override
    public Optional<TagInfo> findByTagName(String tagName) {
        return tagInfoRepository.findByTagName(tagName).map(tagInfo -> tagInfo);
    }

    @Override
    public Optional<TagInfo> findByAlias(String alias) {
        return tagInfoRepository.findByAlias(alias).map(tagInfo -> tagInfo);
    }

    @Override
    public Optional<TagInfo> findByAliasIgnoreCase(String alias) {
        return tagInfoRepository.findFirstByAliasIgnoreCaseOrderById(alias).map(tagInfo -> tagInfo);
    }
}
