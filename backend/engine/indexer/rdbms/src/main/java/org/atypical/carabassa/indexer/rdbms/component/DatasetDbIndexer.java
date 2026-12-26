package org.atypical.carabassa.indexer.rdbms.component;

import java.io.IOException;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.StreamSupport;

import org.apache.commons.lang3.StringUtils;
import org.atypical.carabassa.core.component.indexer.DatasetIndexer;
import org.atypical.carabassa.core.component.tagger.Tagger;
import org.atypical.carabassa.core.component.util.LocalizedMessage;
import org.atypical.carabassa.core.exception.EntityExistsException;
import org.atypical.carabassa.core.exception.EntityNotFoundException;
import org.atypical.carabassa.core.model.Dataset;
import org.atypical.carabassa.core.model.IndexedItem;
import org.atypical.carabassa.core.model.ItemTagInfo;
import org.atypical.carabassa.core.model.SearchCondition;
import org.atypical.carabassa.core.model.SearchCriteria;
import org.atypical.carabassa.core.model.Tag;
import org.atypical.carabassa.core.model.enums.ItemType;
import org.atypical.carabassa.core.model.impl.ItemTagInfoImpl;
import org.atypical.carabassa.core.model.impl.SearchConditionImpl;
import org.atypical.carabassa.core.model.impl.SearchCriteriaImpl;
import org.atypical.carabassa.indexer.rdbms.entity.DatasetEntity;
import org.atypical.carabassa.indexer.rdbms.entity.IndexedItemEntity;
import org.atypical.carabassa.indexer.rdbms.entity.TagEntity;
import org.atypical.carabassa.indexer.rdbms.entity.TagInfoEntity;
import org.atypical.carabassa.indexer.rdbms.entity.specification.ItemSpecification;
import org.atypical.carabassa.indexer.rdbms.repository.DatasetRepository;
import org.atypical.carabassa.indexer.rdbms.repository.IndexedItemRepository;
import org.atypical.carabassa.indexer.rdbms.repository.TagInfoRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.io.Resource;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Component;
import org.springframework.util.Assert;

import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import jakarta.transaction.Transactional;

/**
 * Every change is sent to the database before returning, so that what the database does not accept fails before the
 * service touches any file.
 */
@Component
@Transactional(rollbackOn = Exception.class)
public class DatasetDbIndexer implements DatasetIndexer {

    private static final String DATASET_ID_NOT_FOUND_MESSAGE_KEY = "db.indexer.dataset.id_not_found";
    private static final String DATASET_NAME_NOT_FOUND_MESSAGE_KEY = "db.indexer.dataset.name_not_found";
    private static final String DATASET_EXISTS_MESSAGE_KEY = "db.indexer.dataset.exists";
    private static final String ITEM_NOT_NULL_MESSAGE_KEY = "db.indexer.dataset.item.not_null";
    private static final String ITEM_ID_NOT_FOUND_MESSAGE_KEY = "db.indexer.dataset.item.id_not_found";
    private static final String ITEM_HASH_NOT_FOUND_MESSAGE_KEY = "db.indexer.dataset.item.hash_not_found";
    private static final String ITEM_EXISTS_MESSAGE_KEY = "db.indexer.dataset.item.exists";
    private static final String ITEM_BLANK_FILENAME_MESSAGE_KEY = "db.indexer.dataset.item.blank_filename";
    private static final String ITEM_CONTENT_NULL_MESSAGE_KEY = "db.indexer.dataset.item.content_null";
    private static final String ITEM_HASH_NULL_MESSAGE_KEY = "db.indexer.dataset.item.hash_null";
    private static final String ITEM_NOT_FILE_TYPE_MESSAGE_KEY = "db.indexer.dataset.item.not_file_type";
    private static final String ITEM_TYPE_NULL_MESSAGE_KEY = "db.indexer.dataset.item.type.not_null";
    private static final String METADATA_TAGGER_NOT_FOUND_MESSAGE_KEY = "db.indexer.dataset.metadata_tagger.not_found";
    private static final String TAG_ID_NOT_FOUND_MESSAGE_KEY = "db.indexer.dataset.tag.id_not_found";
    private static final String TAG_NULL_MESSAGE_KEY = "db.indexer.dataset.tag.null";
    private static final String TAG_NAME_NULL_MESSAGE_KEY = "db.indexer.dataset.tag.name_null";
    private static final String TAG_VALUE_NULL_MESSAGE_KEY = "db.indexer.dataset.tag.value_null";
    private static final String ATTR_ID = "id";
    private static final String ATTR_TYPE = "type";
    private static final String ATTR_ON = "on";
    private static final String ATTR_FROM = "from";
    private static final String ATTR_TO = "to";
    private static final String ATTR_MISSING_TAG = "missing_tag";

    @Autowired
    private DatasetRepository datasetRepository;

    @Autowired
    private IndexedItemRepository indexedItemRepository;

    @Autowired
    private LocalizedMessage localizedMessage;

    @Autowired
    private Map<String, Tagger> metadataTaggerByType;

    @Autowired
    private TagInfoRepository tagInfoRepository;

    @PersistenceContext
    private EntityManager em;

    @Override
    public IndexedItem addItem(Dataset dataset, ItemType type, String originalFilename, Resource inputItem)
            throws IOException {
        Assert.notNull(inputItem, localizedMessage.getText(ITEM_NOT_NULL_MESSAGE_KEY));
        IndexedItem indexedItem = build(type, originalFilename, inputItem);
        // a photo can only be in one dataset
        if (indexedItemRepository.existsByHash(indexedItem.getHash())) {
            throw new EntityExistsException(localizedMessage.getText(ITEM_EXISTS_MESSAGE_KEY, indexedItem.getHash()));
        } else {
            return addItem(dataset, indexedItem);
        }
    }

    @Override
    public Long addItemTag(Dataset dataset, Long itemId, Tag tag) {
        Assert.notNull(tag, localizedMessage.getText(TAG_NULL_MESSAGE_KEY));
        Assert.notNull(tag.getName(), localizedMessage.getText(TAG_NAME_NULL_MESSAGE_KEY));
        Assert.notNull(tag.getValue(), localizedMessage.getText(TAG_VALUE_NULL_MESSAGE_KEY));

        IndexedItem item = findItemById(dataset, itemId);

        Optional<Tag> existingTag = item.getTags().stream()
                .filter(t -> t.getName().equals(tag.getName()) &&
                        (t.getValue() == null ? tag.getValue() == null : t.getValue().equals(tag.getValue())))
                .findFirst();

        if (existingTag.isPresent()) {
            return existingTag.get().getId();
        }

        item.getTags().add(tag);
        indexedItemRepository.flush();

        // recover persisted tag to return id
        item = findItemById(dataset, itemId);
        Tag persistedTag = item.getTags().stream().filter(t -> tag.equals(t)).findFirst().get();
        return persistedTag.getId();
    }

    protected IndexedItemEntity build(ItemType type, String originalFilename, Resource inputItem) throws IOException {
        Assert.isTrue(StringUtils.isNotBlank(originalFilename),
                localizedMessage.getText(ITEM_BLANK_FILENAME_MESSAGE_KEY));
        Assert.notNull(inputItem.getInputStream(), localizedMessage.getText(ITEM_CONTENT_NULL_MESSAGE_KEY));
        Assert.notNull(type, localizedMessage.getText(ITEM_TYPE_NULL_MESSAGE_KEY));

        IndexedItemEntity indexedItemEntity = new IndexedItemEntity();

        indexedItemEntity.setType(type);

        indexedItemEntity.setFilename(originalFilename);

        setMetaInfo(indexedItemEntity, inputItem);

        return indexedItemEntity;
    }

    @Override
    public Dataset create(Dataset dataset) {
        String datasetName = dataset.getName();
        Optional<DatasetEntity> persistedDataset = datasetRepository.findByName(datasetName);
        if (persistedDataset.isPresent()) {
            throw new EntityExistsException(localizedMessage.getText(DATASET_EXISTS_MESSAGE_KEY, datasetName));
        } else {
            DatasetEntity datasetEntity = new DatasetEntity(datasetName);
            datasetEntity.setDescription(dataset.getDescription());
            return save(datasetEntity);
        }
    }

    @Override
    public void delete(Dataset dataset) {
        datasetRepository.delete((DatasetEntity) dataset);
        datasetRepository.flush();
    }

    @Override
    public void deleteAll() {
        datasetRepository.deleteAll();
        datasetRepository.flush();
    }

    @Override
    public void deleteItem(IndexedItem item) {
        // Deletes item in an efficient way to avoid problems with large sets
        // performance in hibernate
        indexedItemRepository.delete((IndexedItemEntity) item);
        save(item.getDataset());
    }

    @Override
    public void deleteItemTag(Dataset dataset, Long itemId, Long tagId) {
        IndexedItem item = findItemById(dataset, itemId);
        Tag tag = findItemTagById(dataset, itemId, tagId);
        item.getTags().remove(tag);
        indexedItemRepository.flush();
    }

    @Override
    public List<Dataset> findAll() {
        return StreamSupport.stream(datasetRepository.findAll().spliterator(), false).collect(Collectors.toList());
    }

    @Override
    public Page<Dataset> findAll(Pageable pageable) {
        return datasetRepository.findAll(pageable).map(d -> d);
    }

    @Override
    public Dataset findById(Long datasetId) {
        return findEntityById(datasetId);
    }

    @Override
    public Dataset findByName(String datasetName) {
        return datasetRepository.findByName(datasetName).orElseThrow(() -> new EntityNotFoundException(
                localizedMessage.getText(DATASET_NAME_NOT_FOUND_MESSAGE_KEY, datasetName)));
    }

    @Override
    public IndexedItem findItemByHash(Dataset dataset, String hash) {
        return indexedItemRepository.findItemByHash(dataset, hash).orElseThrow(
                () -> new EntityNotFoundException(localizedMessage.getText(ITEM_HASH_NOT_FOUND_MESSAGE_KEY, hash)));
    }

    @Override
    public IndexedItem findItemById(Dataset dataset, Long itemId) {
        return indexedItemRepository.findItemById(dataset, itemId).orElseThrow(
                () -> new EntityNotFoundException(localizedMessage.getText(ITEM_ID_NOT_FOUND_MESSAGE_KEY, itemId)));
    }

    @Override
    public Page<IndexedItem> findItems(Dataset dataset, Pageable pageable) {
        return findSortedItems(dataset, new SearchCriteriaImpl(), pageable);
    }

    @Override
    public Page<IndexedItem> findItems(Dataset dataset, SearchCriteria searchCriteria, Pageable pageable) {
        Assert.notNull(searchCriteria, "Search criteria can not be null.");
        return findSortedItems(dataset, resolveTagAliases(searchCriteria), pageable);
    }

    @Override
    public Page<ItemTagInfo> findItemTagsByName(Dataset dataset, String tagName, Pageable pageable) {
        String resolvedTagName = resolveTagAlias(tagName);
        return indexedItemRepository.findItemTagsByName(dataset, resolvedTagName, pageable)
                .map(tuple -> new ItemTagInfoImpl((Long) tuple[0], (Tag) tuple[1]));
    }

    @Override
    public Page<String> findDistinctTagValuesByName(Dataset dataset, String tagName, Pageable pageable) {
        String resolvedTagName = resolveTagAlias(tagName);
        // the query has its own order and fails with any other
        Pageable unsortedPageable = PageRequest.of(pageable.getPageNumber(), pageable.getPageSize());
        return indexedItemRepository.findDistinctTagValuesByName(dataset, resolvedTagName, unsortedPageable);
    }

    @Override
    public Tag findItemTagById(Dataset dataset, Long itemId, Long tagId) {
        return findItemById(dataset, itemId).getTags() //
                .stream().filter(t -> tagId.equals(t.getId())) //
                .findFirst().orElseThrow(() -> new EntityNotFoundException(
                        localizedMessage.getText(TAG_ID_NOT_FOUND_MESSAGE_KEY, tagId)));
    }

    @Override
    public IndexedItem reindex(Dataset dataset, Long itemId, Resource inputItem) throws IOException {
        IndexedItem item = findItemById(dataset, itemId);
        item.getTags().removeIf(tag -> tag.getName().startsWith(Tagger.TAG_PREFIX));
        setMetaInfo(item, inputItem);
        item.setModification(Instant.now());
        indexedItemRepository.flush();
        return item;
    }

    @Override
    public Dataset update(Dataset dataset) {
        DatasetEntity entity = findEntityById(dataset.getId());
        String name = dataset.getName();
        // before changing the entity: afterwards, the query itself would save the new name
        if (!name.equals(entity.getName()) && datasetRepository.findByName(name).isPresent()) {
            throw new EntityExistsException(localizedMessage.getText(DATASET_EXISTS_MESSAGE_KEY, name));
        }
        entity.setName(name);
        entity.setDescription(dataset.getDescription());
        return save(entity);
    }

    private DatasetEntity findEntityById(Long datasetId) {
        return datasetRepository.findById(datasetId).orElseThrow(() -> new EntityNotFoundException(
                localizedMessage.getText(DATASET_ID_NOT_FOUND_MESSAGE_KEY, datasetId)));
    }

    private Dataset save(Dataset dataset) {
        return datasetRepository.saveAndFlush((DatasetEntity) dataset);
    }

    private Page<IndexedItem> findSortedItems(Dataset dataset, SearchCriteria searchCriteria, Pageable pageable) {
        // the specification sorts the items, because the repository does not know how to sort by a tag
        Page<IndexedItemEntity> page = indexedItemRepository.findAll(
                new ItemSpecification(dataset, searchCriteria, pageable.getSort()),
                PageRequest.of(pageable.getPageNumber(), pageable.getPageSize()));
        // the page keeps the order that was asked for, or the link to the next one would lose it
        return new PageImpl<>(new ArrayList<>(page.getContent()), pageable, page.getTotalElements());
    }

    private SearchCriteria resolveTagAliases(SearchCriteria searchCriteria) {
        if (searchCriteria == null || searchCriteria.isEmpty()) {
            return searchCriteria;
        }

        SearchCriteriaImpl resolvedCriteria = new SearchCriteriaImpl();
        for (SearchCondition condition : searchCriteria.getConditions()) {
            if (condition.getOperation() == null) {
                resolvedCriteria.add(new SearchConditionImpl(condition.getValue()));
                continue;
            }

            String key = condition.getKey();
            Object value = condition.getValue();

            if (ATTR_MISSING_TAG.equals(key) && value != null) {
                value = resolveSearchAlias(value.toString());
            } else if (!isReservedSearchKey(key)) {
                key = resolveSearchAlias(key);
            }

            resolvedCriteria.add(new SearchConditionImpl(key, condition.getOperation(), value));
        }
        return resolvedCriteria;
    }

    private String resolveTagAlias(String candidate) {
        if (candidate == null) {
            return null;
        }
        return tagInfoRepository.findByAlias(candidate)
                .map(TagInfoEntity::getTagName)
                .orElse(candidate);
    }

    private String resolveSearchAlias(String candidate) {
        if (candidate == null) {
            return null;
        }
        return tagInfoRepository.findByAlias(candidate)
                .or(() -> tagInfoRepository.findFirstByAliasIgnoreCaseOrderById(candidate))
                .map(TagInfoEntity::getTagName)
                .orElse(candidate);
    }

    private boolean isReservedSearchKey(String key) {
        if (key == null) {
            return false;
        }
        return ATTR_ID.equals(key)
                || ATTR_TYPE.equals(key)
                || ATTR_ON.equals(key)
                || ATTR_FROM.equals(key)
                || ATTR_TO.equals(key)
                || ATTR_MISSING_TAG.equals(key);
    }

    private IndexedItem addItem(Dataset dataset, IndexedItem indexedItem) {
        // Saves item in an efficient way to avoid problems with large sets performance
        // in hibernate
        indexedItem.setDataset(dataset);
        indexedItem = indexedItemRepository.saveAndFlush((IndexedItemEntity) indexedItem);
        // detach dataset from session to force reload next time is readed
        em.detach(dataset);
        return indexedItem;
    }

    private void setMetaInfo(IndexedItem indexedItem, Resource inputItem) throws IOException {
        Tagger metadataTagger = metadataTaggerByType.get(indexedItem.getType().normalized() + "MetadataTagger");
        Assert.notNull(metadataTagger,
                localizedMessage.getText(METADATA_TAGGER_NOT_FOUND_MESSAGE_KEY, indexedItem.getType()));

        Set<Tag> tags = metadataTagger.getTags(inputItem).stream().map(TagEntity::new).collect(Collectors.toSet());
        if (indexedItem.getTags() == null) {
            indexedItem.setTags(tags);
        } else {
            indexedItem.getTags().addAll(tags);
        }

        String hash = indexedItem.getFirstTag(Tagger.TAG_HASH).getValue(String.class);
        Assert.notNull(hash, localizedMessage.getText(ITEM_HASH_NULL_MESSAGE_KEY));
        indexedItem.setHash(hash);

        Tag archiveTimeTag = indexedItem.getFirstTag(Tagger.TAG_ARCHIVE_TIME);
        Instant archiveTime = null;
        if (archiveTimeTag != null) {
            archiveTime = archiveTimeTag.getValue(Instant.class);
        } else {
            archiveTime = extractDateFromOriginalName(indexedItem.getFilename());
        }
        indexedItem.setArchiveTime(archiveTime);

        Tag fileTypeTag = indexedItem.getFirstTag(Tagger.TAG_FILE_TYPE);
        Assert.isTrue(fileTypeTag != null, localizedMessage.getText(ITEM_NOT_FILE_TYPE_MESSAGE_KEY));
        String fileType = fileTypeTag.getValue(String.class);
        Assert.isTrue(fileType != null, localizedMessage.getText(ITEM_NOT_FILE_TYPE_MESSAGE_KEY));
        indexedItem.setFormat(fileType);

        indexedItem.setSize(inputItem.contentLength());
    }

    private Instant extractDateFromOriginalName(String filename) {
        final String DATE_REGEX = "\\d{8}_\\d{6}";
        final Pattern pattern = Pattern.compile(DATE_REGEX);

        Matcher matcher = pattern.matcher(filename);

        if (matcher.find()) {
            String dateString = matcher.group();

            DateTimeFormatter formatter = DateTimeFormatter.ofPattern("yyyyMMdd_HHmmss");
            LocalDateTime localDateTime;
            try {
                localDateTime = LocalDateTime.parse(dateString, formatter);
            } catch (DateTimeParseException e) {
                return null;
            }
            return localDateTime.toInstant(ZoneOffset.UTC);
        }

        return null;
    }

}
