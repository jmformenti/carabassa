package org.atypical.carabassa.restapi.controller.impl;

import java.io.File;
import java.io.IOException;
import java.util.List;
import java.util.stream.Collectors;

import org.apache.commons.io.FileUtils;
import org.atypical.carabassa.core.exception.EntityNotFoundException;
import org.atypical.carabassa.core.model.Dataset;
import org.atypical.carabassa.core.model.IndexedItem;
import org.atypical.carabassa.core.model.ItemTagInfo;
import org.atypical.carabassa.core.model.SearchCriteria;
import org.atypical.carabassa.core.model.StoredItem;
import org.atypical.carabassa.core.model.StoredItemThumbnail;
import org.atypical.carabassa.core.model.enums.ItemType;
import org.atypical.carabassa.core.service.DatasetService;
import org.atypical.carabassa.core.search.SearchCriteriaParser;
import org.atypical.carabassa.core.util.MediaTypeDetector;
import org.atypical.carabassa.restapi.controller.DatasetController;
import org.atypical.carabassa.restapi.representation.assembler.DatasetModelAssembler;
import org.atypical.carabassa.restapi.representation.assembler.ItemModelAssembler;
import org.atypical.carabassa.restapi.representation.mapper.DatasetMapper;
import org.atypical.carabassa.restapi.representation.mapper.ItemTagMapper;
import org.atypical.carabassa.restapi.representation.mapper.TagMapper;
import org.atypical.carabassa.restapi.representation.model.DatasetEditableRepresentation;
import org.atypical.carabassa.restapi.representation.model.DatasetEntityRepresentation;
import org.atypical.carabassa.restapi.representation.model.IdRepresentation;
import org.atypical.carabassa.restapi.representation.model.ItemRepresentation;
import org.atypical.carabassa.restapi.representation.model.ItemTagEntityRepresentation;
import org.atypical.carabassa.restapi.representation.model.TagEditableRepresentation;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PagedResourcesAssembler;
import org.springframework.hateoas.PagedModel;
import org.springframework.hateoas.server.RepresentationModelAssembler;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Component;
import org.springframework.web.multipart.MultipartFile;

@Component
public class DatasetControllerImpl implements DatasetController {

    private static final Logger logger = LoggerFactory.getLogger(DatasetControllerImpl.class);

    private static final String TEMP_FILE_PREFIX = "item";

    @Autowired
    private DatasetService datasetService;

    @Autowired
    private DatasetMapper datasetMapper;

    @Autowired
    private TagMapper tagMapper;

    @Autowired
    private ItemTagMapper itemTagMapper;

    @Autowired
    private DatasetModelAssembler datasetModelAssembler;

    @Autowired
    private ItemModelAssembler itemModelAssembler;

    @Autowired
    private PagedResourcesAssembler<Dataset> datasetPagedResourcesAssembler;

    @Autowired
    private PagedResourcesAssembler<IndexedItem> itemPagedResourcesAssembler;

    @Value("${carabassa.tempdir:#{null}}")
    private String tempDirPath;

    @Override
    public IdRepresentation create(DatasetEditableRepresentation datasetRepresentation) throws IOException {
        Dataset dataset = datasetService.create(datasetMapper.toEntity(datasetRepresentation));
        return new IdRepresentation(dataset.getId());
    }

    @Override
    public void delete(Long datasetId) throws IOException {
        datasetService.delete(datasetService.findById(datasetId));
    }

    @Override
    public PagedModel<DatasetEntityRepresentation> findAll(Pageable pageable) {
        Page<Dataset> page = datasetService.findAll(pageable);
        return datasetPagedResourcesAssembler.toModel(page, datasetModelAssembler);
    }

    @Override
    public DatasetEntityRepresentation findById(Long datasetId) {
        return datasetMapper.toRepresentation(datasetService.findById(datasetId));
    }

    @Override
    public DatasetEntityRepresentation findByName(String datasetName) {
        return datasetMapper.toRepresentation(datasetService.findByName(datasetName));
    }

    @Override
    public void update(Long datasetId, DatasetEditableRepresentation datasetRepresentation) throws IOException {
        Dataset changed = datasetMapper.toEntity(datasetRepresentation);
        datasetService.update(datasetId, dataset -> {
            dataset.setName(changed.getName());
            dataset.setDescription(changed.getDescription());
        });
    }

    @Override
    public PagedModel<ItemRepresentation> findItems(Long datasetId, String search, boolean includeTags, Pageable pageable) {
        Dataset dataset = datasetService.findById(datasetId);
        SearchCriteria searchCriteria = search == null ? null : SearchCriteriaParser.parse(search);

        Page<IndexedItem> page;
        if (searchCriteria == null || searchCriteria.isEmpty()) {
            page = datasetService.findItems(dataset, pageable);
        } else {
            page = datasetService.findItems(dataset, searchCriteria, pageable);
        }

        RepresentationModelAssembler<IndexedItem, ItemRepresentation> assembler =
                includeTags ? itemModelAssembler::toDetailedModel : itemModelAssembler;
        return itemPagedResourcesAssembler.toModel(page, assembler);
    }

    @Override
    public ItemRepresentation findItem(Long datasetId, Long itemId) {
        IndexedItem indexedItem = datasetService.findItemById(datasetService.findById(datasetId), itemId);
        return itemModelAssembler.toDetailedModel(indexedItem);
    }

    @Override
    public PagedModel<ItemTagEntityRepresentation> findDatasetItemTagsByName(Long datasetId, String tagName,
            Pageable pageable) {
        Dataset dataset = datasetService.findById(datasetId);
        Page<ItemTagInfo> page = datasetService.findItemTagsByName(dataset, tagName, pageable);
        List<ItemTagEntityRepresentation> pageContent = page.getContent().stream()
                .map(itemTagMapper::toRepresentation)
                .collect(Collectors.toList());
        return PagedModel.of(pageContent,
                new PagedModel.PageMetadata(page.getSize(), page.getNumber(), page.getTotalElements()));
    }

    @Override
    public PagedModel<String> findDistinctValuesByTagName(Long datasetId, String tagName, Pageable pageable) {
        Dataset dataset = datasetService.findById(datasetId);
        Page<String> page = datasetService.findDistinctValuesByTagName(dataset, tagName, pageable);
        return PagedModel.of(page.getContent(), 
                new PagedModel.PageMetadata(page.getSize(), page.getNumber(), page.getTotalElements()));
    }

    @Override
    public void existsItem(Long datasetId, String hash) {
        datasetService.findItemByHash(datasetService.findById(datasetId), hash);
    }

    @Override
    public ResponseEntity<Resource> findItemContent(Long datasetId, Long itemId) throws IOException {
        Dataset dataset = datasetService.findById(datasetId);
        IndexedItem indexedItem = datasetService.findItemById(dataset, itemId);
        StoredItem storedItem = datasetService.getStoredItem(dataset, indexedItem);

        return ResponseEntity.ok() //
                .contentType(
                        MediaType.parseMediaType(indexedItem.getType().normalized() + "/" + indexedItem.getFormat()))
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + indexedItem.getFilename() + "\"")
                .body(storedItem.getResource());
    }

    @Override
    public ResponseEntity<byte[]> findItemThumbnail(Long datasetId, Long itemId) throws IOException {
        Dataset dataset = datasetService.findById(datasetId);
        IndexedItem indexedItem = datasetService.findItemById(dataset, itemId);
        StoredItemThumbnail storedItemThumbnail = datasetService.getStoredItemThumbnail(dataset, indexedItem);

        return ResponseEntity.ok() //
                .contentType(
                        MediaType.parseMediaType(ItemType.IMAGE.normalized() + "/" + storedItemThumbnail.getFormat()))
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        "attachment; filename=\"" + storedItemThumbnail.getFilename() + "\"")
                .body(storedItemThumbnail.getContent());
    }

    @Override
    public IdRepresentation addItem(Long datasetId, MultipartFile file) throws IOException {
        Dataset dataset = datasetService.findById(datasetId);
        ItemType type = MediaTypeDetector.convert(file.getContentType());
        if (type == null) {
            throw new IllegalArgumentException("File type not supported: " + file.getContentType());
        }
        // the indexer reads the file more than once, and the storage moves it instead of copying it
        File tempFile = File.createTempFile(TEMP_FILE_PREFIX, null, tempDirPath == null ? null : new File(tempDirPath));
        try {
            file.transferTo(tempFile);
            IndexedItem indexedItem = datasetService.addItem(dataset, type, file.getOriginalFilename(),
                    new FileSystemResource(tempFile));
            writeThumbnail(dataset, indexedItem);
            return new IdRepresentation(indexedItem.getId());
        } finally {
            FileUtils.deleteQuietly(tempFile);
        }
    }

    /**
     * After the transaction, because it is slow and the dataset is locked until its end. The photo is already saved, and
     * its thumbnail is made the first time that it is asked for.
     */
    private void writeThumbnail(Dataset dataset, IndexedItem indexedItem) {
        try {
            datasetService.getStoredItemThumbnail(dataset, indexedItem);
        } catch (IOException | EntityNotFoundException e) {
            logger.warn("No thumbnail for the new item {} yet: {}", indexedItem.getId(), e.toString());
        }
    }

    @Override
    public IdRepresentation addItemTag(Long datasetId, Long itemId, TagEditableRepresentation tagRepresentation) {
        Dataset dataset = datasetService.findById(datasetId);
        Long tagId = datasetService.addItemTag(dataset, itemId, tagMapper.toEntity(tagRepresentation));
        return new IdRepresentation(tagId);
    }

    @Override
    public void deleteItem(Long datasetId, Long itemId) throws IOException {
        datasetService.deleteItem(datasetService.findById(datasetId), itemId);
    }

    @Override
    public void deleteItemTag(Long datasetId, Long itemId, Long tagId) {
        datasetService.deleteItemTag(datasetService.findById(datasetId), itemId, tagId);
    }

    @Override
    public void reindex(Long datasetId, Long itemId) throws IOException {
        datasetService.reindex(datasetService.findById(datasetId), itemId);
    }

}
