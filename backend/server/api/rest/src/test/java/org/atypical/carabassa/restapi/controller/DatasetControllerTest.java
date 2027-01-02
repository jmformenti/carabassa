package org.atypical.carabassa.restapi.controller;

import org.atypical.carabassa.core.model.Dataset;
import org.atypical.carabassa.core.model.IndexedItem;
import org.atypical.carabassa.core.model.ItemTagInfo;
import org.atypical.carabassa.core.model.SearchCriteria;
import org.atypical.carabassa.core.model.StoredItem;
import org.atypical.carabassa.core.model.StoredItemThumbnail;
import org.atypical.carabassa.core.model.Tag;
import org.atypical.carabassa.core.model.TagInfo;
import org.atypical.carabassa.core.model.enums.ItemType;
import org.atypical.carabassa.core.exception.DatasetBusyException;
import org.atypical.carabassa.core.model.impl.DatasetImpl;
import org.atypical.carabassa.core.model.impl.ItemTagInfoImpl;
import org.atypical.carabassa.core.model.impl.StoredItemImpl;
import org.atypical.carabassa.core.model.impl.StoredItemThumbnailImpl;
import org.atypical.carabassa.core.service.DatasetService;
import org.atypical.carabassa.core.service.TagInfoService;
import org.atypical.carabassa.core.service.UserService;
import org.atypical.carabassa.restapi.configuration.RestApiConfiguration;
import org.atypical.carabassa.restapi.representation.assembler.DatasetModelAssembler;
import org.atypical.carabassa.restapi.representation.assembler.ItemModelAssembler;
import org.atypical.carabassa.restapi.representation.assembler.TagInfoModelAssembler;
import org.atypical.carabassa.restapi.representation.mapper.DatasetMapper;
import org.atypical.carabassa.restapi.representation.mapper.ItemMapper;
import org.atypical.carabassa.restapi.representation.mapper.ItemTagMapper;
import org.atypical.carabassa.restapi.representation.mapper.TagMapper;
import org.atypical.carabassa.restapi.representation.mapper.TagInfoMapper;
import org.atypical.carabassa.restapi.representation.model.BoundingBoxRepresentation;
import org.atypical.carabassa.restapi.representation.model.DatasetEditableRepresentation;
import org.atypical.carabassa.restapi.representation.model.ItemTagEntityRepresentation;
import org.atypical.carabassa.restapi.representation.model.TagEditableRepresentation;
import org.atypical.carabassa.restapi.test.helper.DatasetControllerHelper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.core.io.ClassPathResource;
import org.springframework.core.io.Resource;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PagedResourcesAssembler;
import org.springframework.hateoas.IanaLinkRelations;
import org.springframework.hateoas.Links;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.restdocs.RestDocumentationContextProvider;
import org.springframework.restdocs.RestDocumentationExtension;
import org.springframework.restdocs.hypermedia.LinksSnippet;
import org.springframework.restdocs.payload.FieldDescriptor;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isA;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.when;
import static org.springframework.restdocs.hypermedia.HypermediaDocumentation.linkWithRel;
import static org.springframework.restdocs.hypermedia.HypermediaDocumentation.links;
import static org.springframework.restdocs.mockmvc.MockMvcRestDocumentation.document;
import static org.springframework.restdocs.mockmvc.MockMvcRestDocumentation.documentationConfiguration;
import static org.springframework.restdocs.mockmvc.RestDocumentationRequestBuilders.delete;
import static org.springframework.restdocs.mockmvc.RestDocumentationRequestBuilders.get;
import static org.springframework.restdocs.mockmvc.RestDocumentationRequestBuilders.multipart;
import static org.springframework.restdocs.mockmvc.RestDocumentationRequestBuilders.post;
import static org.springframework.restdocs.mockmvc.RestDocumentationRequestBuilders.put;
import static org.springframework.restdocs.operation.preprocess.Preprocessors.prettyPrint;
import static org.springframework.restdocs.payload.PayloadDocumentation.fieldWithPath;
import static org.springframework.restdocs.payload.PayloadDocumentation.requestFields;
import static org.springframework.restdocs.payload.PayloadDocumentation.responseFields;
import static org.springframework.restdocs.payload.PayloadDocumentation.subsectionWithPath;
import static org.springframework.restdocs.request.RequestDocumentation.parameterWithName;
import static org.springframework.restdocs.request.RequestDocumentation.pathParameters;
import static org.springframework.restdocs.request.RequestDocumentation.queryParameters;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@ContextConfiguration(classes = { RestApiConfiguration.class })
@ExtendWith({ RestDocumentationExtension.class })
@WebMvcTest(DatasetController.class)
public class DatasetControllerTest extends DatasetControllerHelper {

        private final String FAKE_IMG_PATH = "images/fake_test.jpg";

        @Autowired
        private MockMvc mvc;

        @MockitoBean
        private DatasetService datasetService;

        @MockitoBean
        private UserService userService;

        @MockitoBean
        private DatasetMapper datasetMapper;

        @MockitoBean
        private DatasetModelAssembler datasetModelAssembler;

        @MockitoBean
        private ItemModelAssembler itemModelAssembler;

        @MockitoBean
        private ItemMapper itemMapper;

        @MockitoBean
        private TagMapper tagMapper;

        @MockitoBean
        private ItemTagMapper itemTagMapper;

        @MockitoBean
        private TagInfoService tagInfoService;

        @MockitoBean
        private TagInfoMapper tagInfoMapper;

        @MockitoBean
        private TagInfoModelAssembler tagInfoModelAssembler;

        @MockitoBean
        private PagedResourcesAssembler<TagInfo> tagInfoPagedResourcesAssembler;

        private FieldDescriptor[] datasetDescriptor;
        private FieldDescriptor[] datasetEditableDescriptor;
        private FieldDescriptor[] itemDescriptor;
        private FieldDescriptor[] tagEditableDescriptor;
        private LinksSnippet pagingLinks;

        @BeforeEach
        public void setUp(WebApplicationContext webApplicationContext,
                        RestDocumentationContextProvider restDocumentation) {
                this.mvc = MockMvcBuilders.webAppContextSetup(webApplicationContext)
                                .apply(documentationConfiguration(restDocumentation).operationPreprocessors()
                                                .withRequestDefaults(prettyPrint()).withResponseDefaults(prettyPrint()))
                                .build();

                super.initData();

                this.datasetDescriptor = getDatasetDescriptor();
                this.datasetEditableDescriptor = getDatasetEditableDescriptor();
                this.itemDescriptor = getItemDescriptor();
                this.tagEditableDescriptor = getTagEditableDescriptor();
                this.pagingLinks = getPageLinks();
        }

        private FieldDescriptor[] getDatasetEditableDescriptor() {
                return new FieldDescriptor[] { fieldWithPath("name").description("Dataset name"),
                                fieldWithPath("description").description("Dataset description") };
        }

        private FieldDescriptor[] getDatasetDescriptor() {
                return new FieldDescriptor[] { fieldWithPath("id").description("Dataset identifier"),
                                fieldWithPath("name").description("Dataset name"),
                                fieldWithPath("description").description("Dataset description"),
                                fieldWithPath("creation").description("Dataset creation date"),
                                fieldWithPath("modification").description("Dataset last modification date") };
        }

        private FieldDescriptor[] getItemDescriptor() {
                return new FieldDescriptor[] { fieldWithPath("id").description("Item identifier"),
                                fieldWithPath("type").description("Item type"),
                                fieldWithPath("format").description("Item format"),
                                fieldWithPath("filename").description("Item original filename"),
                                fieldWithPath("hash").description("Item unique hash"),
                                fieldWithPath("creation").description("Item date creation in repository"),
                                fieldWithPath("modification").description("Item date last modification in repository"),
                                fieldWithPath("archiveTime").description("Item archived date (by default, shot date)"),
                                fieldWithPath("size").description("Item file size"),
                                fieldWithPath("favorite").description("Item marked as favorite"),
                                fieldWithPath("datasetId").description("Dataset identifier for the item").optional(),
                                fieldWithPath("datasetName").description("Dataset name for the item").optional(),
                                subsectionWithPath("tags[]").description("Array of tags") };
        }

        private FieldDescriptor[] getTagEditableDescriptor() {
                return new FieldDescriptor[] { fieldWithPath("name").description("Tag name"),
                                fieldWithPath("value").description("Tag value"), subsectionWithPath("boundingBox")
                                                .description("Bounding box related")
                                                .type(BoundingBoxRepresentation.class) };
        }

        private LinksSnippet getPageLinks() {
                return links(linkWithRel(IanaLinkRelations.SELF.toString()).description("Current page"),
                                linkWithRel("first").optional().description("The first page of results"),
                                linkWithRel("last").optional().description("The last page of results"),
                                linkWithRel("next").optional().description("The next page of results"),
                                linkWithRel("prev").optional().description("The previous page of results"));
        }

        @Test
        public void createDataset() throws Exception {
                String json = objectMapper
                                .writeValueAsString(new DatasetEditableRepresentation(DATASET_NAME, "description"));

                when(datasetMapper.toEntity(isA(DatasetEditableRepresentation.class))).thenReturn(dataset);
                when(datasetService.create(dataset)).thenReturn(dataset);

                mvc.perform(post("/api/dataset") //
                                .contentType(MediaType.APPLICATION_JSON).content(json)) //
                                .andExpect(status().isCreated()) //
                                .andDo(document("create", //
                                                requestFields(datasetEditableDescriptor),
                                                responseFields(fieldWithPath("id")
                                                                .description("New dataset identifier"))));
        }

        @Test
        public void findAllDatasets() throws Exception {
                Page<Dataset> page = new PageImpl<>(List.of(new DatasetImpl()), PageRequest.of(2, 10), 100L);

                when(datasetService.findAll(isA(Pageable.class))).thenReturn(page);
                when(datasetModelAssembler.toModel(isA(Dataset.class))).thenReturn(datasetRepresentation);

                this.mvc.perform(get("/api/dataset?page=2&size=10")) //
                                .andExpect(status().isOk()) //
                                .andDo(document("find-all", //
                                                queryParameters(parameterWithName("page")
                                                                .description("The page to retrieve"),
                                                                parameterWithName("size")
                                                                                .description("Entries per page")),
                                                pagingLinks, //
                                                responseFields(
                                                                subsectionWithPath("_links")
                                                                                .description("Links to other resources")
                                                                                .type(Links.class),
                                                                subsectionWithPath(
                                                                                "_embedded.datasetEntityRepresentationList[]")
                                                                                .description("List of datasets"),
                                                                subsectionWithPath("page").description("Page metadata")
                                                                                .type(Page.class))));
        }

        @Test
        public void findByDatasetId() throws Exception {
                when(datasetService.findById(DATASET_ID)).thenReturn(dataset);
                when(datasetMapper.toRepresentation(isA(Dataset.class))).thenReturn(datasetRepresentation);

                mvc.perform(get("/api/dataset/{datasetId}", DATASET_ID)) //
                                .andExpect(status().isOk()) //
                                .andDo(document("find-by-id", //
                                                pathParameters(parameterWithName("datasetId")
                                                                .description("Dataset identifier")),
                                                responseFields(datasetDescriptor)));
        }

        @Test
        public void findByDatasetName() throws Exception {
                when(datasetService.findByName(DATASET_NAME)).thenReturn(dataset);
                when(datasetMapper.toRepresentation(isA(Dataset.class))).thenReturn(datasetRepresentation);

                mvc.perform(get("/api/dataset/name/{datasetName}", DATASET_NAME)) //
                                .andExpect(status().isOk()) //
                                .andDo(document("find-by-name", //
                                                pathParameters(parameterWithName("datasetName")
                                                                .description("Dataset name")),
                                                responseFields(datasetDescriptor)));
        }

        @Test
        public void updateDataset() throws Exception {
                String json = objectMapper
                                .writeValueAsString(new DatasetEditableRepresentation(DATASET_NAME, "description"));

                Dataset changed = new DatasetImpl(DATASET_NAME);
                changed.setDescription("description");
                when(datasetMapper.toEntity(isA(DatasetEditableRepresentation.class))).thenReturn(changed);
                Dataset current = new DatasetImpl("current");
                current.setDescription("current description");
                when(datasetService.update(eq(DATASET_ID), any())).thenAnswer(invocation -> {
                        invocation.<Consumer<Dataset>>getArgument(1).accept(current);
                        return current;
                });

                mvc.perform(put("/api/dataset/{datasetId}", DATASET_ID) //
                                .contentType(MediaType.APPLICATION_JSON).content(json)) //
                                .andExpect(status().isNoContent()) //
                                .andDo(document("update", //
                                                pathParameters(parameterWithName("datasetId")
                                                                .description("Dataset identifier")),
                                                requestFields(datasetEditableDescriptor)));

                // the name and the description, on the values that the service has read
                assertEquals(DATASET_NAME, current.getName());
                assertEquals("description", current.getDescription());
        }

        @Test
        public void busyDatasetCanBeTriedAgain() throws Exception {
                when(datasetMapper.toEntity(isA(DatasetEditableRepresentation.class))).thenReturn(dataset);
                when(datasetService.update(eq(DATASET_ID), any()))
                                .thenThrow(new DatasetBusyException("The dataset is being changed. Try again", null));

                mvc.perform(put("/api/dataset/{datasetId}", DATASET_ID) //
                                .contentType(MediaType.APPLICATION_JSON).content("{\"name\":\"trips\"}")) //
                                .andExpect(status().isServiceUnavailable()) //
                                .andExpect(jsonPath("$.message").value("The dataset is being changed. Try again"));
        }

        @Test
        public void unexpectedErrorHidesItsDetail() throws Exception {
                when(datasetService.findById(DATASET_ID)).thenThrow(new IllegalStateException("internal detail"));

                mvc.perform(get("/api/dataset/{datasetId}", DATASET_ID)) //
                                .andExpect(status().isInternalServerError()) //
                                .andExpect(jsonPath("$.message").value("Unexpected error"));
        }

        @Test
        public void conflictInTheDatabaseHidesItsDetail() throws Exception {
                when(datasetService.findById(DATASET_ID)).thenReturn(dataset);
                doThrow(new DataIntegrityViolationException("internal detail")).when(datasetService).delete(dataset);

                mvc.perform(delete("/api/dataset/{datasetId}", DATASET_ID)) //
                                .andExpect(status().isConflict()) //
                                .andExpect(jsonPath("$.message").value("The request conflicts with existing data"));
        }

        @Test
        public void deleteDataset() throws Exception {
                when(datasetService.findById(DATASET_ID)).thenReturn(dataset);
                doNothing().when(datasetService).delete(dataset);

                mvc.perform(delete("/api/dataset/{datasetId}", DATASET_ID)) //
                                .andExpect(status().isNoContent()) //
                                .andDo(document("delete", //
                                                pathParameters(parameterWithName("datasetId")
                                                                .description("Dataset identifier"))));
        }

        @Test
        public void findItems() throws Exception {
                when(datasetService.findById(DATASET_ID)).thenReturn(dataset);
                Page<IndexedItem> page = new PageImpl<>(new ArrayList<>(dataset.getItems()), PageRequest.of(2, 10),
                                100L);
                when(datasetService.findItems(isA(Dataset.class), isA(SearchCriteria.class), isA(Pageable.class)))
                                .thenReturn(page);
                when(itemModelAssembler.toModel(isA(IndexedItem.class))).thenReturn(itemRepresentation);

                mvc.perform(get("/api/dataset/{datasetId}/item?page=0&size=10&search=test:4", DATASET_ID)) //
                                .andExpect(status().isOk()) //
                                .andDo(document("find-items", //
                                                pathParameters(parameterWithName("datasetId")
                                                                .description("Dataset identifier")),
                                                queryParameters(parameterWithName("page")
                                                                .description("The page to retrieve"),
                                                                parameterWithName("size")
                                                                                .description("Entries per page"),
                                                                parameterWithName("search")
                                                                                .description("Search string"),
                                                                parameterWithName("includeTags")
                                                                                .description("Include tags in item representations")
                                                                                .optional()),
                                                pagingLinks, //
                                                responseFields(
                                                                subsectionWithPath("_links")
                                                                                .description("Links to other resources")
                                                                                .type(Links.class),
                                                                subsectionWithPath("_embedded.itemRepresentationList[]")
                                                                                .description("Array of items"),
                                                                subsectionWithPath("page").description("Page metadata")
                                                                                .type(Page.class))));
        }

        @Test
        public void findItem() throws Exception {
                when(datasetService.findById(DATASET_ID)).thenReturn(dataset);
                when(datasetService.findItemById(dataset, ITEM_ID)).thenReturn(indexedItem);
                when(itemModelAssembler.toDetailedModel(indexedItem)).thenReturn(itemRepresentation);

                mvc.perform(get("/api/dataset/{datasetId}/item/{itemId}", DATASET_ID, ITEM_ID)) //
                                .andExpect(status().isOk()) //
                                .andDo(document("find-item",
                                                pathParameters(parameterWithName("datasetId")
                                                                .description("Dataset identifier"),
                                                                parameterWithName("itemId")
                                                                                .description("Item identifier")),
                                                responseFields(itemDescriptor)));
        }

        @Test
        public void findDatasetItemTagsByName() throws Exception {
                when(datasetService.findById(DATASET_ID)).thenReturn(dataset);
                Page<ItemTagInfo> page = new PageImpl<>(List.of(new ItemTagInfoImpl(ITEM_ID, tag)),
                                PageRequest.of(0, 10), 1L);
                when(datasetService.findItemTagsByName(isA(Dataset.class), isA(String.class), isA(Pageable.class)))
                                .thenReturn(page);
                when(itemTagMapper.toRepresentation(isA(ItemTagInfo.class))).thenReturn(new ItemTagEntityRepresentation());

                mvc.perform(get("/api/dataset/{datasetId}/item/tag/{tagName}?page=0&size=10", DATASET_ID,
                                TAG_NAME)) //
                                .andExpect(status().isOk());
        }

        @Test
        public void findDistinctValuesByTagName() throws Exception {
                when(datasetService.findById(DATASET_ID)).thenReturn(dataset);
                Page<String> page = new PageImpl<>(List.of(TAG_VALUE), PageRequest.of(0, 10), 1L);
                when(datasetService.findDistinctValuesByTagName(isA(Dataset.class), isA(String.class),
                                isA(Pageable.class)))
                                .thenReturn(page);

                mvc.perform(get("/api/dataset/{datasetId}/item/tag/{tagName}/values?page=0&size=10", DATASET_ID,
                                TAG_NAME)) //
                                .andExpect(status().isOk());
        }

        @Test
        void existsItem() throws Exception {
                when(datasetService.findById(DATASET_ID)).thenReturn(dataset);
                when(datasetService.findItemByHash(dataset, ITEM_HASH)).thenReturn(indexedItem);

                mvc.perform(get("/api/dataset/{datasetId}/item/exists/{hash}", DATASET_ID, ITEM_HASH)) //
                                .andExpect(status().isOk()) //
                                .andDo(document("exists-item",
                                                pathParameters(parameterWithName("datasetId")
                                                                .description("Dataset identifier"),
                                                                parameterWithName("hash").description(
                                                                                "Item hash (hexadecimal md5 digest)"))));
        }

        @Test
        public void findItemContent() throws Exception {
                when(datasetService.findById(DATASET_ID)).thenReturn(dataset);
                when(datasetService.findItemById(dataset, ITEM_ID)).thenReturn(indexedItem);

                StoredItem storedItem = new StoredItemImpl();
                storedItem.setResource(new ClassPathResource(FAKE_IMG_PATH));
                when(datasetService.getStoredItem(dataset, indexedItem)).thenReturn(storedItem);

                mvc.perform(get("/api/dataset/{datasetId}/item/{itemId}/content", DATASET_ID, ITEM_ID)) //
                                .andExpect(status().isOk()) //
                                .andDo(document("find-item-content",
                                                pathParameters(parameterWithName("datasetId")
                                                                .description("Dataset identifier"),
                                                                parameterWithName("itemId")
                                                                                .description("Item identifier"))));
        }

        @Test
        public void findItemThumbnail() throws Exception {
                when(datasetService.findById(DATASET_ID)).thenReturn(dataset);
                when(datasetService.findItemById(dataset, ITEM_ID)).thenReturn(indexedItem);

                Resource resource = new ClassPathResource(FAKE_IMG_PATH);
                StoredItemThumbnail storedItemThumbnail = new StoredItemThumbnailImpl(resource.getFilename(),
                                "Thumbnail content".getBytes());
                when(datasetService.getStoredItemThumbnail(dataset, indexedItem)).thenReturn(storedItemThumbnail);

                mvc.perform(get("/api/dataset/{datasetId}/item/{itemId}/thumbnail", DATASET_ID, ITEM_ID)) //
                                .andExpect(status().isOk()) //
                                .andDo(document("find-item-thumbnail",
                                                pathParameters(parameterWithName("datasetId")
                                                                .description("Dataset identifier"),
                                                                parameterWithName("itemId")
                                                                                .description("Item identifier"))));
        }

        @Test
        public void addItem() throws Exception {
                Resource resource = new ClassPathResource(FAKE_IMG_PATH);
                byte[] sampleContent = new byte[1000];
                resource.getInputStream().read(sampleContent);

                when(datasetService.findById(DATASET_ID)).thenReturn(dataset);
                when(datasetService.addItem(isA(Dataset.class), isA(ItemType.class), isA(String.class),
                                isA(Resource.class)))
                                .thenReturn(indexedItem);

                MockMultipartFile file = new MockMultipartFile("file", indexedItem.getFilename(), "image/jpg",
                                "Image content".getBytes());

                mvc.perform(multipart("/api/dataset/{datasetId}/item", DATASET_ID).file(file)) //
                                .andExpect(status().isCreated()) //
                                .andDo(document("add-item",
                                                pathParameters(parameterWithName("datasetId")
                                                                .description("Dataset identifier")),
                                                responseFields(fieldWithPath("id")
                                                                .description("New item identifier"))));
        }

        @Test
        public void addItemTag() throws Exception {
                TagEditableRepresentation tagEditableRepresentation = new TagEditableRepresentation(TAG_NAME, TAG_VALUE,
                                new BoundingBoxRepresentation(10, 20, 30, 40));
                String json = objectMapper.writeValueAsString(tagEditableRepresentation);

                when(datasetService.findById(DATASET_ID)).thenReturn(dataset);
                when(tagMapper.toEntity(isA(TagEditableRepresentation.class))).thenReturn(tag);
                when(datasetService.addItemTag(isA(Dataset.class), isA(Long.class), isA(Tag.class))).thenReturn(TAG_ID);

                mvc.perform(post("/api/dataset/{datasetId}/item/{itemId}/tag", DATASET_ID, ITEM_ID) //
                                .contentType(MediaType.APPLICATION_JSON).content(json)) //
                                .andExpect(status().isCreated()) //
                                .andDo(document("add-item-tag",
                                                pathParameters(parameterWithName("datasetId")
                                                                .description("Dataset identifier"),
                                                                parameterWithName("itemId")
                                                                                .description("Item identifier")),
                                                requestFields(tagEditableDescriptor),
                                                responseFields(fieldWithPath("id").description("New tag identifier"))));
        }

        @Test
        public void addItemTagNullValueInvalid() throws Exception {
                TagEditableRepresentation tagEditableRepresentation = new TagEditableRepresentation(TAG_NAME, null,
                                new BoundingBoxRepresentation(10, 20, 30, 40));
                String json = objectMapper.writeValueAsString(tagEditableRepresentation);

                mvc.perform(post("/api/dataset/{datasetId}/item/{itemId}/tag", DATASET_ID, ITEM_ID) //
                                .contentType(MediaType.APPLICATION_JSON).content(json)) //
                                .andExpect(status().isBadRequest());
        }

        @Test
        public void deleteItem() throws Exception {
                when(datasetService.findById(DATASET_ID)).thenReturn(dataset);
                when(datasetService.findItemById(dataset, ITEM_ID)).thenReturn(indexedItem);
                doNothing().when(datasetService).deleteItem(dataset, ITEM_ID);

                mvc.perform(delete("/api/dataset/{datasetId}/item/{itemId}", DATASET_ID, ITEM_ID)) //
                                .andExpect(status().isNoContent()) //
                                .andDo(document("delete-item",
                                                pathParameters(parameterWithName("datasetId")
                                                                .description("Dataset identifier"),
                                                                parameterWithName("itemId")
                                                                                .description("Item identifier"))));
        }

        @Test
        public void deleteItemTag() throws Exception {
                when(datasetService.findById(DATASET_ID)).thenReturn(dataset);
                when(datasetService.findItemById(dataset, ITEM_ID)).thenReturn(indexedItem);
                doNothing().when(datasetService).deleteItemTag(dataset, ITEM_ID, TAG_ID);

                mvc.perform(delete("/api/dataset/{datasetId}/item/{itemId}/tag/{tagId}", DATASET_ID, ITEM_ID, TAG_ID)) //
                                .andExpect(status().isNoContent()) //
                                .andDo(document("delete-item-tag",
                                                pathParameters(parameterWithName("datasetId")
                                                                .description("Dataset identifier"),
                                                                parameterWithName("itemId")
                                                                                .description("Item identifier"),
                                                                parameterWithName("tagId")
                                                                                .description("Tag identifier"))));
        }

        @Test
        public void reindex() throws Exception {
                when(datasetService.findById(DATASET_ID)).thenReturn(dataset);
                when(datasetService.findItemById(dataset, ITEM_ID)).thenReturn(indexedItem);
                doNothing().when(datasetService).reindex(dataset, ITEM_ID);

                mvc.perform(put("/api/dataset/{datasetId}/item/{itemId}/reindex", DATASET_ID, ITEM_ID)) //
                                .andExpect(status().isNoContent()) //
                                .andDo(document("reindex-item",
                                                pathParameters(parameterWithName("datasetId")
                                                                .description("Dataset identifier"),
                                                                parameterWithName("itemId")
                                                                                .description("Item identifier"))));
        }

}
