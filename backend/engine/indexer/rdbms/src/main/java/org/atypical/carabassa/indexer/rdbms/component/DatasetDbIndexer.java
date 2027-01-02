package org.atypical.carabassa.indexer.rdbms.component;

import java.time.Instant;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.stream.Collectors;
import java.util.stream.StreamSupport;

import org.atypical.carabassa.core.component.indexer.DatasetIndexer;
import org.atypical.carabassa.core.component.tagger.Tagger;
import org.atypical.carabassa.core.component.util.LocalizedMessage;
import org.atypical.carabassa.core.exception.DatasetBusyException;
import org.atypical.carabassa.core.exception.EntityExistsException;
import org.atypical.carabassa.core.exception.EntityNotFoundException;
import org.atypical.carabassa.core.model.Dataset;
import org.atypical.carabassa.core.model.IndexedItem;
import org.atypical.carabassa.core.model.ItemTagInfo;
import org.atypical.carabassa.core.model.SearchCriteria;
import org.atypical.carabassa.core.model.Tag;
import org.atypical.carabassa.core.model.impl.ItemTagInfoImpl;
import org.atypical.carabassa.indexer.rdbms.entity.DatasetEntity;
import org.atypical.carabassa.indexer.rdbms.entity.IndexedItemEntity;
import org.atypical.carabassa.indexer.rdbms.entity.TagEntity;
import org.atypical.carabassa.indexer.rdbms.entity.specification.ItemSpecification;
import org.atypical.carabassa.indexer.rdbms.repository.DatasetRepository;
import org.atypical.carabassa.indexer.rdbms.repository.IndexedItemRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Component;
import org.springframework.util.Assert;

import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import jakarta.persistence.LockTimeoutException;
import jakarta.persistence.PessimisticLockException;
import jakarta.persistence.PersistenceContext;

/**
 * The services open the transactions. Every change is sent to the database before returning, so that what the database
 * does not accept fails before the service touches any file.
 */
@Component
public class DatasetDbIndexer implements DatasetIndexer {

    private static final String DATASET_ID_NOT_FOUND_MESSAGE_KEY = "db.indexer.dataset.id_not_found";
    private static final String DATASET_NAME_NOT_FOUND_MESSAGE_KEY = "db.indexer.dataset.name_not_found";
    private static final String DATASET_BUSY_MESSAGE_KEY = "db.indexer.dataset.busy";
    private static final String DATASET_EXISTS_MESSAGE_KEY = "db.indexer.dataset.exists";
    private static final String ITEM_ID_NOT_FOUND_MESSAGE_KEY = "db.indexer.dataset.item.id_not_found";
    private static final String ITEM_HASH_NOT_FOUND_MESSAGE_KEY = "db.indexer.dataset.item.hash_not_found";
    private static final String TAG_ID_NOT_FOUND_MESSAGE_KEY = "db.indexer.dataset.tag.id_not_found";

    @Autowired
    private DatasetRepository datasetRepository;

    @Autowired
    private IndexedItemRepository indexedItemRepository;

    @Autowired
    private LocalizedMessage localizedMessage;

    @PersistenceContext
    private EntityManager em;

    @Value("${carabassa.default-tz}")
    private ZoneId defaultTimeZone;

    @Override
    public IndexedItem addItem(Dataset dataset, IndexedItem item) {
        DatasetEntity datasetEntity = findEntityById(dataset.getId());
        IndexedItemEntity itemEntity = new IndexedItemEntity();
        itemEntity.setType(item.getType());
        itemEntity.setFilename(item.getFilename());
        itemEntity.setTags(new HashSet<>());
        copyMetadata(item, itemEntity);
        // Saves item in an efficient way to avoid problems with large sets performance
        // in hibernate
        itemEntity.setDataset(datasetEntity);
        indexedItemRepository.saveAndFlush(itemEntity);
        // detach dataset from session to force reload next time is readed
        em.detach(datasetEntity);
        return itemEntity;
    }

    @Override
    public Long addItemTag(Dataset dataset, Long itemId, Tag tag) {
        TagEntity newTag = new TagEntity(tag);
        findItemById(dataset, itemId).getTags().add(newTag);
        indexedItemRepository.flush();
        return newTag.getId();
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
            return datasetRepository.saveAndFlush(datasetEntity);
        }
    }

    @Override
    public void delete(Dataset dataset) {
        datasetRepository.delete(findEntityById(dataset.getId()));
        datasetRepository.flush();
    }

    @Override
    public void deleteAll() {
        datasetRepository.deleteAll();
        datasetRepository.flush();
    }

    @Override
    public void deleteItem(Dataset dataset, IndexedItem item) {
        // Deletes item in an efficient way to avoid problems with large sets
        // performance in hibernate. A dataset that has already read its items would save this one again.
        em.detach(findEntityById(dataset.getId()));
        indexedItemRepository.deleteById(item.getId());
        indexedItemRepository.flush();
    }

    @Override
    public void deleteItemTag(Dataset dataset, Long itemId, Long tagId) {
        IndexedItem item = findItemById(dataset, itemId);
        Tag tag = findItemTagById(dataset, itemId, tagId);
        item.getTags().remove(tag);
        indexedItemRepository.flush();
    }

    @Override
    public boolean existsItem(String hash) {
        return indexedItemRepository.existsByHash(hash);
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
        return indexedItemRepository.findItemByHash(dataset.getId(), hash).orElseThrow(
                () -> new EntityNotFoundException(localizedMessage.getText(ITEM_HASH_NOT_FOUND_MESSAGE_KEY, hash)));
    }

    @Override
    public IndexedItem findItemById(Dataset dataset, Long itemId) {
        return indexedItemRepository.findItemById(dataset.getId(), itemId).orElseThrow(
                () -> new EntityNotFoundException(localizedMessage.getText(ITEM_ID_NOT_FOUND_MESSAGE_KEY, itemId)));
    }

    @Override
    public Page<IndexedItem> findItems(Dataset dataset, SearchCriteria searchCriteria, Pageable pageable) {
        Assert.notNull(searchCriteria, "Search criteria can not be null.");
        // the specification sorts the items, because the repository does not know how to sort by a tag
        Page<IndexedItemEntity> page = indexedItemRepository.findAll(
                new ItemSpecification(dataset, searchCriteria, pageable.getSort(), defaultTimeZone),
                PageRequest.of(pageable.getPageNumber(), pageable.getPageSize()));
        // the page keeps the order that was asked for, or the link to the next one would lose it
        return new PageImpl<>(new ArrayList<>(page.getContent()), pageable, page.getTotalElements());
    }

    @Override
    public Page<IndexedItem> findItems(SearchCriteria searchCriteria, Pageable pageable) {
        return findItems(null, searchCriteria, pageable);
    }

    @Override
    public Page<ItemTagInfo> findItemTagsByName(Dataset dataset, String tagName, Pageable pageable) {
        // without an order, the pages could repeat or skip tags
        Pageable sortedPageable = pageable.getSort().isSorted() ? pageable
                : PageRequest.of(pageable.getPageNumber(), pageable.getPageSize(), Sort.by("id", "t.id"));
        return indexedItemRepository.findItemTagsByName(dataset.getId(), tagName, sortedPageable)
                .map(tuple -> new ItemTagInfoImpl((Long) tuple[0], (Tag) tuple[1]));
    }

    @Override
    public Page<String> findDistinctTagValuesByName(Dataset dataset, String tagName, Pageable pageable) {
        // the query has its own order and fails with any other
        Pageable unsortedPageable = PageRequest.of(pageable.getPageNumber(), pageable.getPageSize());
        return indexedItemRepository.findDistinctTagValuesByName(dataset.getId(), tagName, unsortedPageable);
    }

    @Override
    public Dataset lock(Long datasetId) {
        // the session may already have it, with the name that it had then, and locking it would not read it again
        em.detach(findEntityById(datasetId));
        try {
            DatasetEntity entity = em.find(DatasetEntity.class, datasetId, LockModeType.PESSIMISTIC_WRITE);
            if (entity == null) {
                throw new EntityNotFoundException(localizedMessage.getText(DATASET_ID_NOT_FOUND_MESSAGE_KEY, datasetId));
            }
            return entity;
        } catch (LockTimeoutException | PessimisticLockException e) {
            throw new DatasetBusyException(localizedMessage.getText(DATASET_BUSY_MESSAGE_KEY), e);
        }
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
        return datasetRepository.saveAndFlush(entity);
    }

    @Override
    public IndexedItem updateItemMetadata(Dataset dataset, Long itemId, IndexedItem metadata) {
        IndexedItem item = findItemById(dataset, itemId);
        item.getTags().removeIf(tag -> tag.getName().startsWith(Tagger.TAG_PREFIX));
        copyMetadata(metadata, item);
        item.setModification(Instant.now());
        indexedItemRepository.flush();
        return item;
    }

    private void copyMetadata(IndexedItem source, IndexedItem target) {
        source.getTags().forEach(tag -> target.getTags().add(new TagEntity(tag)));
        target.setHash(source.getHash());
        target.setArchiveTime(source.getArchiveTime());
        target.setFormat(source.getFormat());
        target.setSize(source.getSize());
    }

    private DatasetEntity findEntityById(Long datasetId) {
        return datasetRepository.findById(datasetId).orElseThrow(() -> new EntityNotFoundException(
                localizedMessage.getText(DATASET_ID_NOT_FOUND_MESSAGE_KEY, datasetId)));
    }

    private Tag findItemTagById(Dataset dataset, Long itemId, Long tagId) {
        return findItemById(dataset, itemId).getTags() //
                .stream().filter(t -> tagId.equals(t.getId())) //
                .findFirst().orElseThrow(() -> new EntityNotFoundException(
                        localizedMessage.getText(TAG_ID_NOT_FOUND_MESSAGE_KEY, tagId)));
    }

}
