package org.atypical.carabassa.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.params.provider.Arguments.arguments;
import static org.mockito.Mockito.doThrow;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Base64;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

import javax.imageio.ImageIO;

import org.atypical.carabassa.core.exception.DatasetBusyException;
import org.atypical.carabassa.core.exception.EntityExistsException;
import org.atypical.carabassa.core.exception.OperationNotAllowedException;
import org.atypical.carabassa.core.model.Dataset;
import org.atypical.carabassa.core.model.TagInfo;
import org.atypical.carabassa.core.model.enums.ValueType;
import org.atypical.carabassa.core.model.impl.BoundingBoxImpl;
import org.atypical.carabassa.core.model.impl.DatasetImpl;
import org.atypical.carabassa.core.model.impl.TagImpl;
import org.atypical.carabassa.core.model.impl.TagInfoImpl;
import org.atypical.carabassa.core.service.DatasetService;
import org.atypical.carabassa.core.service.TagInfoService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.core.io.ClassPathResource;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.InvalidDataAccessApiUsageException;
import org.springframework.data.domain.Pageable;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.servlet.MockMvc;

import com.jayway.jsonpath.JsonPath;

/** The tools as an agent calls them, without authentication. */
@SpringBootTest(properties = "spring.datasource.url=jdbc:h2:mem:mcp;DB_CLOSE_ON_EXIT=FALSE")
@AutoConfigureMockMvc
@ExtendWith(OutputCaptureExtension.class)
public class McpServerIT {

    private static final String PHOTO_DATE = "2005:01:17 16:20:40";

    @Autowired
    private MockMvc mvc;

    @Autowired
    private TagInfoService tagInfoService;

    @MockitoSpyBean
    private DatasetService datasetService;

    private Long photosId;
    private Long familyId;

    @BeforeEach
    public void createDatasets() throws Exception {
        datasetService.deleteAll();
        tagInfoService.findAll(Pageable.unpaged()).forEach(tagInfo -> tagInfoService.delete(tagInfo.getId()));
        photosId = createDataset("photos", "Holidays");
        familyId = createDataset("family", null);
    }

    @Test
    public void listOfTools() throws Exception {
        String answer = send("tools/list", "{}");

        assertThat(namesOfTools(answer, true, false))
                .containsExactlyInAnyOrder("list_datasets", "get_dataset", "get_dataset_by_name", "list_items",
                        "get_item", "get_item_thumbnail", "item_exists_by_hash", "list_items_by_tag", "list_tag_values",
                        "list_tag_infos", "get_tag_info");
        assertThat(namesOfTools(answer, false, false)).containsExactlyInAnyOrder("create_dataset", "update_dataset",
                "reindex_item", "add_item_tag", "create_tag_info", "update_tag_info");
        assertThat(namesOfTools(answer, false, true)).containsExactlyInAnyOrder("delete_dataset", "delete_item",
                "delete_item_tag", "delete_tag_info");
        assertThat(JsonPath.<List<Object>>read(answer, "$.result.tools[*]")).hasSize(21);
        assertThat(JsonPath.<List<Boolean>>read(answer, "$.result.tools[*].annotations.openWorldHint"))
                .hasSize(21).containsOnly(false);
    }

    @Test
    public void nothingChangesWithoutAuthentication() throws Exception {
        Long itemId = addPhoto(PHOTO_DATE);
        Long tagId = addTag(itemId, new TagImpl("person", "Maria"));
        Long tagInfoId = createTagInfo("person", null, null, ValueType.STRING);
        String before = McpWriteToolsIT.everything(mvc, "");

        for (String params : McpWriteToolsIT.callsOfWriteTools(send("tools/list", "{}"),
                Map.of("datasetId", photosId, "itemId", itemId, "tagId", tagId, "tagInfoId", tagInfoId))) {
            String answer = send("tools/call", params);
            assertThat(JsonPath.<Boolean>read(answer, "$.result.isError")).as(params).isTrue();
            assertThat(JsonPath.<String>read(answer, "$.result.content[0].text").lines()).as(params)
                    .containsOnly("Write tools need authentication to be enabled.");
        }
        assertThat(McpWriteToolsIT.everything(mvc, "")).isEqualTo(before);
    }

    @Test
    public void toolsGiveTheDataOfTheApi() throws Exception {
        Map<String, Object> photos = datasetOfTheApi(photosId);
        Map<String, Object> family = datasetOfTheApi(familyId);

        assertThat(result("list_datasets", "{}"))
                .isEqualTo(Map.of("items", List.of(photos, family), "page", 0, "size", 20, "total", 2));
        assertThat(result("list_datasets", "{\"page\":1,\"size\":1}"))
                .isEqualTo(Map.of("items", List.of(family), "page", 1, "size", 1, "total", 2));
        assertThat(result("get_dataset", "{\"datasetId\":" + photosId + "}")).isEqualTo(photos);
        assertThat(result("get_dataset_by_name", "{\"datasetName\":\"family\"}")).isEqualTo(family);
    }

    @Test
    public void itemsAreTheOnesOfTheApi() throws Exception {
        Long itemId = addPhoto(PHOTO_DATE);
        addTag(itemId, new TagImpl("person", "Maria", ValueType.STRING, new BoundingBoxImpl(1, 2, 3, 4)));
        addTag(itemId, new TagImpl("person", "Anna"));
        addTag(itemId, new TagImpl("rating", 5L));
        addTag(itemId, new TagImpl("birthday", "2005-01-17"));
        Map<String, Object> item = itemOfTheApi(itemId);
        Map<String, Object> itemWithoutTags = without(item, "tags");
        assertThat(item.toString()).contains("minX", "Anna");

        assertThat(result("get_item", "{\"datasetId\":%d,\"itemId\":%d}".formatted(photosId, itemId))).isEqualTo(item);
        assertThat(result("list_items", "{\"datasetId\":%d,\"includeTags\":true}".formatted(photosId)))
                .isEqualTo(Map.of("items", List.of(item), "page", 0, "size", 20, "total", 1));
        assertThat(result("list_items", "{\"datasetId\":%d}".formatted(photosId)))
                .isEqualTo(Map.of("items", List.of(itemWithoutTags), "page", 0, "size", 20, "total", 1));
        assertThat(result("list_items", "{\"datasetId\":%d}".formatted(familyId))).containsEntry("total", 0);
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
            "person:Maria                | 1",
            "person:Maria on:2005 type:I | 1",
            "person:\\\"Maria Puig\\\"   | 0",
            "person:Maria type:V         | 0"
    })
    public void searchOfItems(String search, int found) throws Exception {
        addTag(addPhoto(PHOTO_DATE), new TagImpl("person", "Maria"));
        addPhoto("2006:01:17 16:20:40");

        assertThat(result("list_items", "{\"datasetId\":%d,\"search\":\"%s\"}".formatted(photosId, search)))
                .containsEntry("total", found);
    }

    @Test
    public void newestItemsFirst() throws Exception {
        Long old = addPhoto("2004:01:17 16:20:40");
        Long newest = addPhoto("2006:01:17 16:20:40");
        Long first = addPhoto(PHOTO_DATE);
        // the same date, in another file
        Long second = addItem("copy.jpg", "image/jpeg", photo(PHOTO_DATE + "\0", PHOTO_DATE + "\1"));

        assertThat(pagesOfOne("list_items", "\"datasetId\":" + photosId, 4, "id"))
                .containsExactly(newest, second, first, old);
    }

    @ParameterizedTest
    @CsvSource({ "jpg, image/jpeg", "png, image/png", "gif, image/gif" })
    public void agentSeesTheThumbnail(String format, String type) throws Exception {
        Long itemId = addItem("drawing." + format, "image/" + format, drawing(format));

        String answer = send("tools/call", "{\"name\":\"get_item_thumbnail\",\"arguments\":{\"datasetId\":%d,\"itemId\":%d}}"
                .formatted(photosId, itemId));

        assertThat(JsonPath.<Boolean>read(answer, "$.result.isError")).as(answer).isFalse();
        Map<String, Object> image = JsonPath.<List<Map<String, Object>>>read(answer, "$.result.content").getFirst();
        assertThat(image).containsOnlyKeys("type", "data", "mimeType")
                .containsEntry("type", "image").containsEntry("mimeType", type);
        byte[] bytes = Base64.getDecoder().decode((String) image.get("data"));
        assertThat(bytes).isEqualTo(mvc.perform(get("/api/dataset/{datasetId}/item/{itemId}/thumbnail", photosId, itemId))
                .andReturn().getResponse().getContentAsByteArray());
        assertThat(ImageIO.read(new ByteArrayInputStream(bytes)).getWidth()).isEqualTo(200);
    }

    @Test
    public void itemByItsHash() throws Exception {
        Long itemId = addPhoto(PHOTO_DATE);
        String arguments = "{\"datasetId\":%d,\"fileHash\":\"%s\"}";
        Object hash = itemOfTheApi(itemId).get("hash");

        assertThat(result("item_exists_by_hash", arguments.formatted(photosId, hash)))
                .isEqualTo(Map.of("exists", true, "itemId", itemId.intValue()));
        assertThat(result("item_exists_by_hash", arguments.formatted(photosId, "none"))).isEqualTo(Map.of("exists", false));
        assertThat(result("item_exists_by_hash", arguments.formatted(familyId, hash))).isEqualTo(Map.of("exists", false));
    }

    @Test
    public void tagsAndValuesAreTheOnesOfTheApi() throws Exception {
        Long first = addPhoto(PHOTO_DATE);
        Long second = addPhoto("2006:01:17 16:20:40");
        Long tag1 = addTag(second, new TagImpl("person", "Maria"));
        Long tag2 = addTag(first, new TagImpl("person", "Maria"));
        Long tag3 = addTag(second, new TagImpl("person", "Anna"));
        String arguments = "{\"datasetId\":%d,\"tagName\":\"person\"}".formatted(photosId);
        String path = "/api/dataset/" + photosId + "/item/tag/person";

        assertThat(result("list_items_by_tag", arguments)).isEqualTo(Map.of("items",
                this.<List<Object>>read(path, "$._embedded.itemTagEntityRepresentationList"), "page", 0, "size", 20, "total", 3));
        assertThat(pagesOfOne("list_items_by_tag", "\"tagName\":\"person\",\"datasetId\":" + photosId, 3, "tagId"))
                .containsExactly(tag2, tag1, tag3);
        assertThat(result("list_tag_values", arguments))
                .isEqualTo(Map.of("items", List.of("Anna", "Maria"), "page", 0, "size", 50, "total", 2));
    }

    @Test
    public void tagInfosAreTheOnesOfTheApi() throws Exception {
        Long personId = createTagInfo("person", "Who is in the photo", "who", ValueType.STRING);
        Long ratingId = createTagInfo("rating", null, null, ValueType.LONG);
        Map<String, Object> person = without(read("/api/tag-info/" + personId, "$"), "_links");
        Map<String, Object> rating = without(read("/api/tag-info/" + ratingId, "$"), "_links");

        assertThat(result("get_tag_info", "{\"tagInfoId\":" + personId + "}")).isEqualTo(person);
        assertThat(result("list_tag_infos", "{}"))
                .isEqualTo(Map.of("items", List.of(person, rating), "page", 0, "size", 50, "total", 2));
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
            "list_datasets     | ",
            "list_items        | \"datasetId\":%d,",
            "list_items_by_tag | \"datasetId\":%d,\"tagName\":\"person\",",
            "list_tag_values   | \"datasetId\":%d,\"tagName\":\"person\",",
            "list_tag_infos    | "
    })
    public void pageHas100ElementsAtMost(String tool, String arguments) throws Exception {
        String others = arguments == null ? "" : arguments.formatted(photosId);

        assertThat(result(tool, "{" + others + "\"size\":100}")).containsEntry("size", 100);
        assertThat(result(tool, "{" + others + "\"size\":101}")).containsEntry("size", 100);
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
            "get_dataset         | {\"datasetId\":0}         | Dataset id=0 not found",
            "get_dataset_by_name | {\"datasetName\":\"none\"} | Dataset name=none not found",
            "list_datasets       | {\"size\":0}              | Page size must not be less than one",
            "get_item            | {\"datasetId\":%d,\"itemId\":0} | Item id=0 not found",
            "get_item_thumbnail  | {\"datasetId\":%d,\"itemId\":0} | Item id=0 not found",
            "item_exists_by_hash | {\"datasetId\":0,\"fileHash\":\"none\"} | Dataset id=0 not found",
            "list_items          | {\"datasetId\":0}         | Dataset id=0 not found",
            "list_items          | {\"datasetId\":%d,\"search\":\"on:hello\"} | Error parsing date value hello",
            "get_tag_info        | {\"tagInfoId\":0}         | TagInfo id=0 not found"
    })
    public void agentReadsTheReason(String tool, String arguments, String reason) throws Exception {
        assertThat(error(tool, arguments.formatted(photosId))).containsOnly(reason);
    }

    @ParameterizedTest
    @MethodSource("failures")
    public void agentReadsWhatTheApiWouldSay(RuntimeException failure, String reason) throws Exception {
        doThrow(failure).when(datasetService).findByName("photos");

        assertThat(error("get_dataset_by_name", "{\"datasetName\":\"photos\"}")).containsOnly(reason);
    }

    public static Stream<Arguments> failures() {
        return Stream.of(
                arguments(new EntityExistsException("Dataset photos already exists"), "Dataset photos already exists"),
                arguments(new OperationNotAllowedException("It cannot be changed"), "It cannot be changed"),
                arguments(new DatasetBusyException("The dataset is being changed. Try again", null),
                        "The dataset is being changed. Try again"),
                arguments(new InvalidDataAccessApiUsageException("detail", new IllegalArgumentException("Wrong value")),
                        "Wrong value"),
                arguments(new InvalidDataAccessApiUsageException("detail",
                        new IllegalArgumentException("detail", new IllegalStateException("detail"))), "Invalid request"),
                arguments(new InvalidDataAccessApiUsageException("detail"), "Invalid request"),
                arguments(new DataIntegrityViolationException("detail"), "The request conflicts with existing data"));
    }

    @Test
    public void faultOfTheServerIsOnlyInTheLog(CapturedOutput output) throws Exception {
        doThrow(new IllegalStateException("the disk is full")).when(datasetService).findByName("photos");

        assertThat(error("get_dataset_by_name", "{\"datasetName\":\"photos\"}")).containsOnly("Unexpected error");
        assertThat(output).contains("Unexpected error in the tool get_dataset_by_name", "the disk is full");
    }

    private List<String> namesOfTools(String answer, boolean readOnly, boolean destructive) {
        return JsonPath.read(answer, "$.result.tools[?(@.annotations.readOnlyHint == %b && @.annotations.destructiveHint == %b)].name"
                .formatted(readOnly, destructive));
    }

    private Long createDataset(String name, String description) throws Exception {
        Dataset dataset = new DatasetImpl(name);
        dataset.setDescription(description);
        return datasetService.create(dataset).getId();
    }

    private Map<String, Object> datasetOfTheApi(Long datasetId) throws Exception {
        return read("/api/dataset/" + datasetId, "$");
    }

    /** The photo of the tests taken at another time, so that it is another file. */
    private Long addPhoto(String date) throws Exception {
        return addItem("IMG_VALID.jpg", "image/jpeg", photo(PHOTO_DATE, date));
    }

    private byte[] photo(String text, String newText) throws Exception {
        String photo = new ClassPathResource("images/IMG_VALID.jpg").getContentAsString(StandardCharsets.ISO_8859_1);
        assertThat(photo).contains(text);
        return photo.replace(text, newText).getBytes(StandardCharsets.ISO_8859_1);
    }

    private byte[] drawing(String format) throws Exception {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ImageIO.write(new BufferedImage(400, 300, BufferedImage.TYPE_INT_RGB), format, out);
        return out.toByteArray();
    }

    /** Through the API, because the service moves the file that it is given. */
    private Long addItem(String filename, String type, byte[] content) throws Exception {
        String answer = mvc.perform(multipart("/api/dataset/{datasetId}/item", photosId)
                .file(new MockMultipartFile("file", filename, type, content)))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return JsonPath.<Integer>read(answer, "$.id").longValue();
    }

    private Long addTag(Long itemId, TagImpl tag) throws Exception {
        return datasetService.addItemTag(datasetService.findById(photosId), itemId, tag);
    }

    private Long createTagInfo(String tagName, String description, String alias, ValueType type) {
        TagInfo tagInfo = new TagInfoImpl();
        tagInfo.setTagName(tagName);
        tagInfo.setDescription(description);
        tagInfo.setAlias(alias);
        tagInfo.setSortable(true);
        tagInfo.setType(type);
        return tagInfoService.create(tagInfo).getId();
    }

    /** Without what the tools do not give, and with the tags in their order. */
    private Map<String, Object> itemOfTheApi(Long itemId) throws Exception {
        Map<String, Object> item = without(read("/api/dataset/" + photosId + "/item/" + itemId, "$"), "_links",
                "favorite", "datasetId", "datasetName");
        List<Map<String, Object>> tags = JsonPath.read(item, "$.tags");
        item.put("tags", tags.stream().map(tag -> without(tag, "_links"))
                .sorted(Comparator.<Map<String, Object>, String>comparing(tag -> (String) tag.get("name"))
                        .thenComparing(tag -> (Integer) tag.get("id"))).toList());
        return item;
    }

    private Map<String, Object> without(Map<String, Object> fields, String... names) {
        Map<String, Object> rest = new LinkedHashMap<>(fields);
        rest.keySet().removeAll(List.of(names));
        return rest;
    }

    private <T> T read(String path, String expression) throws Exception {
        return JsonPath.read(mvc.perform(get(path)).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString(), expression);
    }

    /** A field of each element, asking for them one by one. */
    private List<Long> pagesOfOne(String tool, String arguments, int total, String field) throws Exception {
        List<Long> values = new ArrayList<>();
        for (int page = 0; page < total; page++) {
            Map<String, Object> result = result(tool, "{%s,\"page\":%d,\"size\":1}".formatted(arguments, page));
            values.add(JsonPath.<Integer>read(result, "$.items[0]." + field).longValue());
        }
        return values;
    }

    /** What a tool answers, whole: a link or any other field that the API does not have would be there. */
    private Map<String, Object> result(String tool, String arguments) throws Exception {
        return JsonPath.read(call(tool, arguments, false), "$");
    }

    /** The lines of an error, because the library writes the reason twice. */
    private Stream<String> error(String tool, String arguments) throws Exception {
        return call(tool, arguments, true).lines();
    }

    private String call(String tool, String arguments, boolean isError) throws Exception {
        String answer = send("tools/call", "{\"name\":\"" + tool + "\",\"arguments\":" + arguments + "}");
        assertThat(JsonPath.<Boolean>read(answer, "$.result.isError")).as(answer).isEqualTo(isError);
        assertThat(JsonPath.<List<Object>>read(answer, "$.result.content")).hasSize(1);
        return JsonPath.read(answer, "$.result.content[0].text");
    }

    private String send(String method, String params) throws Exception {
        return mvc.perform(post("/mcp").contentType(MediaType.APPLICATION_JSON)
                .accept(MediaType.APPLICATION_JSON, MediaType.TEXT_EVENT_STREAM)
                .content("{\"jsonrpc\":\"2.0\",\"id\":1,\"method\":\"" + method + "\",\"params\":" + params + "}"))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andReturn().getResponse().getContentAsString();
    }

}
