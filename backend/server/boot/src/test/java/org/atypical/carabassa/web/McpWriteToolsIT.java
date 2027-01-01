package org.atypical.carabassa.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.doAnswer;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import java.util.stream.Collectors;

import org.atypical.carabassa.core.component.indexer.DatasetIndexer;
import org.atypical.carabassa.core.service.DatasetService;
import org.atypical.carabassa.core.service.TagInfoService;
import org.atypical.carabassa.security.service.JwtService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.core.io.ClassPathResource;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.servlet.MockMvc;

import com.jayway.jsonpath.JsonPath;

/** The tools that change data, with authentication. */
@SpringBootTest(properties = {
        "carabassa.auth.enabled=true",
        "carabassa.auth.jwt.secret=mcpWriteToolsITSecretOnlyForTestsThatIsLongEnoughForHmacSha256",
        "spring.datasource.url=jdbc:h2:mem:mcpwrite;DB_CLOSE_ON_EXIT=FALSE"
})
@AutoConfigureMockMvc
public class McpWriteToolsIT {

    private static final String DONE = "\"Done\"";

    @Autowired
    private MockMvc mvc;

    @Autowired
    private JwtService jwtService;

    @Autowired
    private DatasetService datasetService;

    @MockitoSpyBean
    private DatasetIndexer datasetIndexer;

    @Autowired
    private TagInfoService tagInfoService;

    private String session;
    private String token;
    private Integer datasetId;
    private Integer itemId;
    private Integer tagId;
    private Integer tagInfoId;

    @BeforeEach
    public void createData() throws Exception {
        datasetService.deleteAll();
        tagInfoService.findAll(Pageable.unpaged()).forEach(tagInfo -> tagInfoService.delete(tagInfo.getId()));
        session = "Bearer " + jwtService.generateToken("admin", "ADMIN");
        token = createToken(true);
        datasetId = id(call("create_dataset", "\"name\":\"photos\",\"description\":\"Holidays\""));
        itemId = JsonPath.read(mvc.perform(multipart("/api/dataset/{datasetId}/item", datasetId)
                .file(new MockMultipartFile("file", "IMG_VALID.jpg", "image/jpeg",
                        new ClassPathResource("images/IMG_VALID.jpg").getContentAsByteArray()))
                .header(HttpHeaders.AUTHORIZATION, session))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString(), "$.id");
        tagId = id(call("add_item_tag", "<item>,\"name\":\"person\",\"value\":\"Maria\""));
        tagInfoId = id(call("create_tag_info", "\"tagName\":\"year\",\"description\":\"When\",\"alias\":\"any\","
                + "\"internal\":true,\"sortable\":true,\"showInHelp\":false,\"type\":\"LONG\""));
    }

    @Test
    public void nothingChangesWithAReadOnlyToken() throws Exception {
        String before = everything(mvc, session);
        token = createToken(false);

        for (String params : callsOfWriteTools(send("tools/list", "{}"),
                Map.of("datasetId", datasetId, "itemId", itemId, "tagId", tagId, "tagInfoId", tagInfoId))) {
            assertThat(text(params, true).lines()).as(params).containsOnly(
                    "This token is read-only. Create one with read and write permission in the Profile page.");
        }
        assertThat(everything(mvc, session)).isEqualTo(before);
    }

    @Test
    public void sessionChangesData() throws Exception {
        token = session;

        assertThat(call("update_dataset", "<dataset>,\"name\":\"trips\"")).isEqualTo(DONE);

        assertThat(this.<String>api("/dataset/" + datasetId, "$.name")).isEqualTo("trips");
    }

    @Test
    public void createDataset() throws Exception {
        Integer id = id(call("create_dataset", "\"name\":\"family\",\"description\":\" \""));

        assertThat(this.<Map<String, Object>>api("/dataset/" + id, "$"))
                .containsEntry("name", "family").containsEntry("description", null);
        assertThat(this.<String>api("/dataset/" + datasetId, "$.description")).isEqualTo("Holidays");
    }

    @ParameterizedTest
    @CsvSource(nullValues = "null", value = {
            "'\"name\":\"trips\"', trips, Holidays",
            "'\"description\":\"Summer\"', photos, Summer",
            "'\"description\":\"\"', photos, null",
            "'\"name\":\"trips\",\"description\":\"Summer\"', trips, Summer"
    })
    public void updateDatasetOnlyChangesWhatIsGiven(String given, String name, String description) throws Exception {
        assertThat(call("update_dataset", "<dataset>," + given)).isEqualTo(DONE);

        assertThat(this.<Map<String, Object>>api("/dataset/" + datasetId, "$"))
                .containsEntry("name", name).containsEntry("description", description);
        // the files moved with it
        mvc.perform(get("/api/dataset/{datasetId}/item/{itemId}/content", datasetId, itemId)
                .header(HttpHeaders.AUTHORIZATION, session)).andExpect(status().isOk());
    }

    @Test
    public void datasetRenamedWhileTheAgentChangesItsDescription() throws Exception {
        // just before the tool locks it: until then, nothing that it has read is kept
        AtomicBoolean armed = new AtomicBoolean(true);
        doAnswer(invocation -> {
            if (armed.getAndSet(false)) {
                meanwhile(() -> change("/dataset/" + datasetId, "{\"name\":\"trips\",\"description\":\"Holidays\"}"));
            }
            return invocation.callRealMethod();
        }).when(datasetIndexer).lock(anyLong());

        assertThat(call("update_dataset", "<dataset>,\"description\":\"Summer\"")).isEqualTo(DONE);

        assertThat(this.<Map<String, Object>>api("/dataset/" + datasetId, "$"))
                .containsEntry("name", "trips").containsEntry("description", "Summer");
        mvc.perform(get("/api/dataset/{datasetId}/item/{itemId}/content", datasetId, itemId)
                .header(HttpHeaders.AUTHORIZATION, session)).andExpect(status().isOk());
    }

    @Test
    public void deleteDataset() throws Exception {
        assertThat(call("delete_dataset", "<dataset>")).isEqualTo(DONE);

        assertThat(this.<Integer>api("/dataset", "$.page.totalElements")).isZero();
    }

    @Test
    public void deleteItem() throws Exception {
        assertThat(call("delete_item", "<item>")).isEqualTo(DONE);

        assertThat(found("type:I")).isZero();
    }

    @Test
    public void reindexItem() throws Exception {
        String path = "/dataset/" + datasetId + "/item/" + itemId;
        String cameraTag = "$.tags[?(@.name == 'meta.Model')].id";
        Integer cameraTagId = this.<List<Integer>>api(path, cameraTag).getFirst();
        call("delete_item_tag", "<item>,\"tagId\":" + cameraTagId);
        assertThat(this.<List<Integer>>api(path, cameraTag)).isEmpty();

        assertThat(call("reindex_item", "<item>")).isEqualTo(DONE);

        assertThat(this.<List<Integer>>api(path, cameraTag)).hasSize(1);
        assertThat(found("person:Maria")).isEqualTo(1);
    }

    @Test
    public void tagsOfAnItem() throws Exception {
        assertThat(found("person:Maria")).isEqualTo(1);
        call("add_item_tag", "<item>,\"name\":\"asText\",\"value\":\"2023\"");
        call("add_item_tag", "<item>,\"name\":\"asNumber\",\"value\":\"2023\",\"type\":\"LONG\"");
        assertThat(found("asText:2023")).isEqualTo(1);
        assertThat(found("asText>2020")).isZero();
        assertThat(found("asNumber>2020")).isEqualTo(1);

        assertThat(call("delete_item_tag", "<item>,\"tagId\":" + tagId)).isEqualTo(DONE);

        assertThat(found("person:Maria")).isZero();
        assertThat(found("asNumber>2020")).isEqualTo(1);
    }

    @Test
    public void tagInfosWithoutAlias() throws Exception {
        Integer first = id(call("create_tag_info", "\"tagName\":\"first\""));
        Integer second = id(call("create_tag_info", "\"tagName\":\"second\",\"alias\":\"\""));

        for (Integer id : List.of(first, second)) {
            Map<String, Object> tagInfo = api("/tag-info/" + id, "$");
            assertThat(tagInfo).containsEntry("alias", null).containsEntry("description", null)
                    .containsEntry("internal", false).containsEntry("sortable", false)
                    .containsEntry("showInHelp", true).containsEntry("type", "STRING");
        }
    }

    @ParameterizedTest
    @CsvSource(nullValues = "null", value = {
            "'', year, When, any, true, true, false, LONG",
            "'\"tagName\":\"century\"', century, When, any, true, true, false, LONG",
            "'\"description\":\"Then\"', year, Then, any, true, true, false, LONG",
            "'\"description\":\"\",\"alias\":\"\"', year, null, null, true, true, false, LONG",
            "'\"alias\":\"other\"', year, When, other, true, true, false, LONG",
            "'\"internal\":false', year, When, any, false, true, false, LONG",
            "'\"sortable\":false', year, When, any, true, false, false, LONG",
            "'\"showInHelp\":true', year, When, any, true, true, true, LONG",
            "'\"type\":\"DATE\"', year, When, any, true, true, false, DATE"
    })
    public void updateTagInfoOnlyChangesWhatIsGiven(String given, String tagName, String description, String alias,
            boolean internal, boolean sortable, boolean showInHelp, String type) throws Exception {
        assertThat(call("update_tag_info", "\"tagInfoId\":" + tagInfoId + (given.isEmpty() ? "" : "," + given)))
                .isEqualTo(DONE);

        assertThat(this.<Map<String, Object>>api("/tag-info/" + tagInfoId, "$")).containsEntry("tagName", tagName)
                .containsEntry("description", description).containsEntry("alias", alias)
                .containsEntry("internal", internal).containsEntry("sortable", sortable)
                .containsEntry("showInHelp", showInHelp).containsEntry("type", type);
    }

    @Test
    public void updatesKeepTheSpacesOfWhatIsNotGiven() throws Exception {
        // the API saves the texts as they come
        change("/dataset/" + datasetId, "{\"name\":\"photos\",\"description\":\" Holidays \"}");
        change("/tag-info/" + tagInfoId, "{\"tagName\":\"year\",\"description\":\" When \",\"alias\":\" any \",\"type\":\"LONG\"}");

        call("update_dataset", "<dataset>,\"name\":\"trips\"");
        call("update_tag_info", "<tagInfo>,\"sortable\":true");

        assertThat(this.<String>api("/dataset/" + datasetId, "$.description")).isEqualTo(" Holidays ");
        assertThat(this.<Map<String, Object>>api("/tag-info/" + tagInfoId, "$"))
                .containsEntry("description", " When ").containsEntry("alias", " any ").containsEntry("sortable", true);
    }

    @ParameterizedTest
    @CsvSource({"true, true", "yes, true", "false, false", "no, false"})
    public void booleanTag(String value, boolean saved) throws Exception {
        call("add_item_tag", "<item>,\"name\":\"seen\",\"value\":\"" + value + "\",\"type\":\"BOOLEAN\"");

        assertThat(this.<List<Object>>api("/dataset/" + datasetId + "/item/" + itemId, "$.tags[?(@.name == 'seen')].value"))
                .containsExactly(saved);
    }

    @Test
    public void deleteTagInfo() throws Exception {
        assertThat(call("delete_tag_info", "\"tagInfoId\":" + tagInfoId)).isEqualTo(DONE);

        assertThat(this.<Integer>api("/tag-info", "$.page.totalElements")).isZero();
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
            "create_dataset  | \"name\":\"photos\"                             | Dataset name=photos already exists",
            "create_dataset  | \"name\":\"\"                                   | Dataset name not valid",
            "update_dataset  | <dataset>,\"name\":\"\"                         | Dataset name not valid",
            "update_dataset  | \"datasetId\":0                                 | Dataset id=0 not found",
            "delete_dataset  | \"datasetId\":0                                 | Dataset id=0 not found",
            "delete_item     | <dataset>,\"itemId\":0                          | Item id=0 not found",
            "reindex_item    | <dataset>,\"itemId\":0                          | Item id=0 not found",
            "add_item_tag    | <item>,\"name\":\"\",\"value\":\"x\"            | Tag name cannot be empty",
            "add_item_tag    | <item>,\"name\":\"y\",\"value\":\"x\",\"type\":\"LONG\" | Invalid number value: x",
            "add_item_tag    | <item>,\"name\":\"y\",\"value\":\"x\",\"type\":\"BOOLEAN\" | Invalid boolean value: x",
            "delete_item_tag | <item>,\"tagId\":0                              | Tag id=0 not found",
            "create_tag_info | \"tagName\":\"\"                                | Tag name cannot be empty",
            "create_tag_info | \"tagName\":\"year\"                            | Tag name=year already exists",
            "create_tag_info | \"tagName\":\"x\",\"alias\":\"any\"             | Tag alias=any already exists",
            "update_tag_info | <tagInfo>,\"tagName\":\"\"                      | Tag name cannot be empty",
            "update_tag_info | \"tagInfoId\":0                                 | TagInfo id=0 not found",
            "delete_tag_info | \"tagInfoId\":0                                 | TagInfo id=0 not found"
    })
    public void agentReadsTheReason(String tool, String arguments, String reason) throws Exception {
        String before = everything(mvc, session);

        assertThat(text(params(tool, arguments), true).lines()).containsOnly(reason);

        assertThat(everything(mvc, session)).isEqualTo(before);
    }

    /**
     * A call to each tool that is not marked as read-only, with its required parameters. They are taken from the list, so
     * that a new tool is also checked.
     */
    static List<String> callsOfWriteTools(String listOfTools, Map<String, ?> ids) {
        List<Map<String, Object>> tools = JsonPath.read(listOfTools, "$.result.tools[?(@.annotations.readOnlyHint == false)]");
        assertThat(tools).hasSizeGreaterThanOrEqualTo(10);
        return tools.stream().map(tool -> JsonPath.<List<String>>read(tool, "$.inputSchema.required").stream()
                .map(name -> "\"" + name + "\":" + ids.entrySet().stream().filter(id -> id.getKey().equals(name))
                        .map(id -> id.getValue().toString()).findFirst().orElse("\"new\""))
                .collect(Collectors.joining(",", "{\"name\":\"" + tool.get("name") + "\",\"arguments\":{", "}}"))).toList();
    }

    /** All the data that the tools can change, as the API gives it. */
    static String everything(MockMvc mvc, String authorization) throws Exception {
        StringBuilder all = new StringBuilder();
        String datasets = read(mvc, authorization, "/dataset");
        all.append(datasets).append(read(mvc, authorization, "/tag-info"));
        for (Integer id : JsonPath.<List<Integer>>read(datasets, "$._embedded.datasetEntityRepresentationList[*].id")) {
            all.append(read(mvc, authorization, "/dataset/" + id + "/item?includeTags=true"));
        }
        return all.toString();
    }

    private static String read(MockMvc mvc, String authorization, String path) throws Exception {
        return mvc.perform(get("/api" + path).header(HttpHeaders.AUTHORIZATION, authorization))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
    }

    /** Another request, in another thread, that ends before this one goes on. */
    private void meanwhile(Action action) throws Exception {
        AtomicReference<Throwable> failure = new AtomicReference<>();
        Thread thread = new Thread(() -> {
            try {
                action.run();
            } catch (Exception | AssertionError e) {
                failure.set(e);
            }
        });
        thread.start();
        thread.join(TimeUnit.MINUTES.toMillis(1));
        if (failure.get() != null) {
            throw new IllegalStateException(failure.get());
        }
    }

    @FunctionalInterface
    private interface Action {
        void run() throws Exception;
    }

    private <T> T api(String path, String expression) throws Exception {
        return JsonPath.read(read(mvc, session, path), expression);
    }

    private void change(String path, String body) throws Exception {
        mvc.perform(put("/api" + path).header(HttpHeaders.AUTHORIZATION, session)
                .contentType(MediaType.APPLICATION_JSON).content(body)).andExpect(status().isNoContent());
    }

    private int found(String search) throws Exception {
        return JsonPath.read(call("list_items", "<dataset>,\"search\":\"" + search + "\""), "$.total");
    }

    private Integer id(String result) {
        return JsonPath.read(result, "$.id");
    }

    private String createToken(boolean writable) throws Exception {
        return "Bearer " + JsonPath.read(mvc.perform(post("/api/auth/me/tokens").header(HttpHeaders.AUTHORIZATION, session)
                .contentType(MediaType.APPLICATION_JSON).content("{\"name\":\"" + UUID.randomUUID() + "\",\"writable\":" + writable + "}"))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString(), "$.token");
    }

    private String params(String tool, String arguments) {
        return "{\"name\":\"" + tool + "\",\"arguments\":{" + arguments.replace("<item>", "<dataset>,\"itemId\":" + itemId)
                .replace("<dataset>", "\"datasetId\":" + datasetId).replace("<tagInfo>", "\"tagInfoId\":" + tagInfoId) + "}}";
    }

    private String call(String tool, String arguments) throws Exception {
        return text(params(tool, arguments), false);
    }

    private String text(String params, boolean isError) throws Exception {
        String answer = send("tools/call", params);
        assertThat(JsonPath.<Boolean>read(answer, "$.result.isError")).as(answer).isEqualTo(isError);
        return JsonPath.read(answer, "$.result.content[0].text");
    }

    private String send(String method, String params) throws Exception {
        return mvc.perform(post("/mcp").contentType(MediaType.APPLICATION_JSON).header(HttpHeaders.AUTHORIZATION, token)
                .accept(MediaType.APPLICATION_JSON, MediaType.TEXT_EVENT_STREAM)
                .content("{\"jsonrpc\":\"2.0\",\"id\":1,\"method\":\"" + method + "\",\"params\":" + params + "}"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
    }

}
