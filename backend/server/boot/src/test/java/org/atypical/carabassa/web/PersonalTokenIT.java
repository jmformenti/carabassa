package org.atypical.carabassa.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.matchesPattern;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.nullValue;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.head;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;

import org.apache.commons.codec.digest.DigestUtils;
import org.atypical.carabassa.core.service.DatasetService;
import org.atypical.carabassa.security.service.JwtService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.core.io.ClassPathResource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.ResultMatcher;
import org.springframework.test.web.servlet.request.AbstractMockHttpServletRequestBuilder;

import com.jayway.jsonpath.JsonPath;

@SpringBootTest(properties = {
        "carabassa.auth.enabled=true",
        "carabassa.auth.jwt.secret=personalTokenITSecretOnlyForTestsThatIsLongEnoughForHmacSha256",
        "spring.datasource.url=jdbc:h2:mem:personaltoken;DB_CLOSE_ON_EXIT=FALSE",
        // with this level, Spring writes every answer in the log
        "logging.level.org.springframework.web.servlet.mvc.method.annotation.RequestResponseBodyMethodProcessor=TRACE",
        // without a language model, also when the environment has one
        "carabassa.llm.url="
})
@AutoConfigureMockMvc
@ExtendWith(OutputCaptureExtension.class)
public class PersonalTokenIT {

    private static final String DATASET_URL = "/api/dataset";
    private static final String USERS_URL = "/api/auth/users";
    private static final String TOKENS_URL = "/api/auth/me/tokens";
    private static final String TAG_INFO_URL = "/api/tag-info";

    private static final String WRITABLE = "\"writable\":true";

    /** All that the API can do, except reading and asking. */
    private static final List<String> CHANGES = List.of(
            "POST /api/dataset", "PUT /api/dataset/1", "DELETE /api/dataset/1",
            "POST /api/dataset/1/item", "PUT /api/dataset/1/item/1/reindex", "DELETE /api/dataset/1/item/1",
            "POST /api/dataset/1/item/1/tag", "DELETE /api/dataset/1/item/1/tag/1",
            "POST /api/tag-info", "PUT /api/tag-info/1", "DELETE /api/tag-info/1");
    /** All that needs a session. */
    private static final List<String> ACCOUNTS = List.of(
            "GET /api/auth/users", "POST /api/auth/users", "PUT /api/auth/users/1", "DELETE /api/auth/users/1",
            "GET /api/auth/me/tokens", "POST /api/auth/me/tokens", "DELETE /api/auth/me/tokens/1",
            "PUT /api/auth/me/password", "PUT /api/auth/me/default-dataset", "POST /api/auth/refresh");

    @Autowired
    private MockMvc mvc;

    @Autowired
    private JwtService jwtService;

    @Autowired
    private DatasetService datasetService;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @BeforeEach
    public void deleteAll() throws Exception {
        datasetService.deleteAll();
        for (Integer id : ids("admin", USERS_URL, "$[?(@.username != 'admin')].id")) {
            session("admin", delete(USERS_URL + "/" + id)).andExpect(status().isNoContent());
        }
        for (Integer id : ids("admin", TOKENS_URL, "$[*].id")) {
            session("admin", delete(TOKENS_URL + "/" + id)).andExpect(status().isNoContent());
        }
    }

    @Test
    public void createUseAndRevoke() throws Exception {
        String answer = create("admin", "agent").andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").isNumber())
                .andExpect(jsonPath("$.name").value("agent"))
                .andExpect(jsonPath("$.createdAt").isNotEmpty())
                .andExpect(jsonPath("$.token").value(matchesPattern("cbs_[A-Za-z0-9_-]{43}")))
                .andExpect(jsonPath("$.length()").value(6))
                .andReturn().getResponse().getContentAsString();
        String token = JsonPath.read(answer, "$.token");
        token(token, get(DATASET_URL)).andExpect(status().isOk());

        session("admin", delete(TOKENS_URL + "/" + JsonPath.read(answer, "$.id"))).andExpect(status().isNoContent());

        token(token, get(DATASET_URL)).andExpect(status().isUnauthorized());
        session("admin", get(TOKENS_URL)).andExpect(jsonPath("$.length()").value(0));
    }

    @Test
    public void listOfTokens() throws Exception {
        createToken("admin", "first");
        createToken("admin", "second", WRITABLE, "\"expiration\":\"NEVER\"");

        session("admin", get(TOKENS_URL)).andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].name").value("second"))
                .andExpect(jsonPath("$[1].name").value("first"))
                .andExpect(jsonPath("$[0].id").isNumber())
                .andExpect(jsonPath("$[0].createdAt").isNotEmpty())
                .andExpect(jsonPath("$[0].writable").value(true))
                .andExpect(jsonPath("$[0].expiresAt").value(nullValue()))
                .andExpect(jsonPath("$[0].length()").value(5))
                .andExpect(jsonPath("$[1].writable").value(false))
                .andExpect(jsonPath("$[1].expiresAt").isNotEmpty());
    }

    @Test
    public void onlyTheNameIsRequired() throws Exception {
        create("admin", "agent").andExpect(status().isCreated())
                .andExpect(jsonPath("$.writable").value(false))
                .andExpect(expiresAfter(365));
    }

    @ParameterizedTest
    @CsvSource({"DAYS_30, 30", "DAYS_90, 90", "YEAR_1, 365"})
    public void expirationOfTheToken(String expiration, int days) throws Exception {
        create("admin", "agent", "\"expiration\":\"" + expiration + "\"").andExpect(status().isCreated())
                .andExpect(expiresAfter(days));
    }

    @Test
    public void tokenThatNeverExpires() throws Exception {
        String answer = create("admin", "agent", "\"expiration\":\"NEVER\"").andExpect(status().isCreated())
                .andExpect(jsonPath("$.expiresAt").value(nullValue()))
                .andReturn().getResponse().getContentAsString();

        token(JsonPath.read(answer, "$.token"), get(DATASET_URL)).andExpect(status().isOk());
    }

    @Test
    public void wrongPermissionOrExpiration() throws Exception {
        create("admin", "agent", "\"writable\":\"yes\"").andExpect(status().isBadRequest())
                .andExpect(message("writable: Invalid value yes"));
        create("admin", "agent", "\"expiration\":\"DAYS_7\"").andExpect(status().isBadRequest())
                .andExpect(message("expiration: Invalid value DAYS_7"));
        // not the fourth one of the list, which never expires
        create("admin", "agent", "\"expiration\":3").andExpect(status().isBadRequest())
                .andExpect(message("expiration: Invalid value 3"));

        session("admin", get(TOKENS_URL)).andExpect(jsonPath("$.length()").value(0));
    }

    @Test
    public void expiredToken() throws Exception {
        String token = createToken("admin", "agent", WRITABLE);
        token(token, get(DATASET_URL)).andExpect(status().isOk());

        jdbcTemplate.update("update PERSONAL_TOKENS set EXPIRES_AT = CREATED_AT");

        token(token, get(DATASET_URL)).andExpect(status().isUnauthorized());
        token(token, json(post(DATASET_URL), "{\"name\":\"photos\"}")).andExpect(status().isUnauthorized());
        token(token, listOfTools()).andExpect(status().isUnauthorized());
        session("admin", get(TOKENS_URL)).andExpect(jsonPath("$[*].name").value("agent"));
    }

    @Test
    public void tokenIsOnlyInTheAnswerThatCreatesIt(CapturedOutput output) throws Exception {
        String token = createToken("admin", "agent");
        token(token, get(DATASET_URL)).andExpect(status().isOk());
        token(token + "x", get(DATASET_URL)).andExpect(status().isUnauthorized());
        mvc.perform(get(DATASET_URL).param("token", token)).andExpect(status().isUnauthorized());

        session("admin", get(TOKENS_URL)).andExpect(content().string(not(containsString(token))));
        List<Map<String, Object>> saved = jdbcTemplate.queryForList("select * from PERSONAL_TOKENS");
        assertEquals(1, saved.size());
        assertEquals(DigestUtils.sha256Hex(token), saved.get(0).get("TOKEN_HASH"));
        assertFalse(saved.get(0).containsValue(token), "The token is in the database");
        assertFalse(output.getAll().contains(token), "The token is in the log");
    }

    @Test
    public void readOnlyTokenReadsAndAsks() throws Exception {
        createUser("anna");
        Integer datasetId = createDataset();
        Integer itemId = createFavorite(datasetId, "anna");
        String token = createToken("anna", "agent");

        token(token, get(DATASET_URL + "/" + datasetId)).andExpect(status().isOk());
        token(token, head(DATASET_URL + "/" + datasetId)).andExpect(status().isOk());
        token(token, get(DATASET_URL + "/" + datasetId + "/item/" + itemId + "/thumbnail")).andExpect(status().isOk());
        // it is the user who reads
        token(token, get("/api/user/favorite")).andExpect(status().isOk())
                .andExpect(jsonPath("$._embedded.itemRepresentationList[*].id").value(itemId));
        // the request arrives, but the tests have no language model
        token(token, json(post(DATASET_URL + "/" + datasetId + "/ask"), "{\"question\":\"photos of 2017\"}"))
                .andExpect(status().isServiceUnavailable());
    }

    @Test
    public void readOnlyTokenCannotChangeAnything() throws Exception {
        createUser("anna");

        for (String username : List.of("admin", "anna")) {
            assertForbidden(createToken(username, "agent"), CHANGES);
        }
        token(createToken("admin", "other"), delete(DATASET_URL + "/1")).andExpect(message("Access Denied"));
    }

    @Test
    public void noTokenManagesTheAccounts() throws Exception {
        createUser("anna");

        for (String username : List.of("admin", "anna")) {
            assertForbidden(createToken(username, "reader"), ACCOUNTS);
            assertForbidden(createToken(username, "writer", WRITABLE), ACCOUNTS);
        }
    }

    @Test
    public void writableTokenChangesTheData() throws Exception {
        createUser("anna");
        String token = createToken("anna", "agent", WRITABLE);
        String tag = "{\"name\":\"city\",\"value\":\"Girona\"}";
        String tagInfo = "{\"tagName\":\"city\",\"type\":\"STRING\",\"description\":\"%s\"}";

        String dataset = DATASET_URL + "/" + created(token, json(post(DATASET_URL), "{\"name\":\"photos\"}"));
        String item = dataset + "/item/" + created(token, upload(dataset + "/item"));
        String itemTag = item + "/tag/" + created(token, json(post(item + "/tag"), tag));
        String info = TAG_INFO_URL + "/" + created(token, json(post(TAG_INFO_URL), tagInfo.formatted("Where it is")));

        token(token, json(put(dataset), "{\"name\":\"holidays\"}")).andExpect(status().isNoContent());
        token(token, get(dataset)).andExpect(jsonPath("$.name").value("holidays"));
        token(token, json(put(info), tagInfo.formatted("The city"))).andExpect(status().isNoContent());
        token(token, get(info)).andExpect(jsonPath("$.description").value("The city"));
        token(token, put(item + "/reindex")).andExpect(status().isNoContent());

        for (String url : List.of(itemTag, info, item, dataset)) {
            token(token, delete(url)).andExpect(status().isNoContent());
        }
        for (String url : List.of(info, item, dataset)) {
            token(token, get(url)).andExpect(status().isNotFound());
        }
    }

    @Test
    public void mcpServerNeedsATokenOrASession() throws Exception {
        String token = createToken("admin", "agent");

        mvc.perform(listOfTools()).andExpect(status().isUnauthorized());
        token("wrong", listOfTools()).andExpect(status().isUnauthorized());
        token(token + "x", listOfTools()).andExpect(status().isUnauthorized());
        token(token, listOfTools()).andExpect(status().isOk())
                .andExpect(jsonPath("$.result.tools[*].name", hasItem("list_datasets")));
        session("admin", listOfTools()).andExpect(status().isOk())
                .andExpect(jsonPath("$.result.tools[*].name", hasItem("list_datasets")));
    }

    @Test
    public void tokenOfADisabledOrDeletedUser() throws Exception {
        Integer id = createUser("anna");
        String token = createToken("anna", "agent");

        changeUser(id, "anna", false);
        token(token, get(DATASET_URL)).andExpect(status().isUnauthorized());
        changeUser(id, "anna", true);
        token(token, get(DATASET_URL)).andExpect(status().isOk());

        session("admin", delete(USERS_URL + "/" + id)).andExpect(status().isNoContent());
        token(token, get(DATASET_URL)).andExpect(status().isUnauthorized());
    }

    @Test
    public void newNameOrPasswordOfTheUser() throws Exception {
        Integer id = createUser("anna");
        String token = createToken("anna", "agent");

        session("anna", json(put("/api/auth/me/password"), "{\"password\":\"other\"}")).andExpect(status().isNoContent());
        token(token, get(DATASET_URL)).andExpect(status().isOk());

        changeUser(id, "berta", true);
        token(token, get(DATASET_URL)).andExpect(status().isOk());
        session("berta", get(TOKENS_URL)).andExpect(jsonPath("$[*].name").value("agent"));
    }

    @Test
    public void tokenInTheUrl() throws Exception {
        String token = createToken("admin", "agent");

        mvc.perform(get(DATASET_URL).param("token", token)).andExpect(status().isUnauthorized());
        mvc.perform(get(DATASET_URL).param("token", jwtService.generateToken("admin", "ADMIN")))
                .andExpect(status().isOk());
    }

    @Test
    public void tokensOfAnotherUser() throws Exception {
        createUser("anna");
        String token = createToken("anna", "agent");
        Integer id = ids("anna", TOKENS_URL, "$[*].id").get(0);

        session("admin", get(TOKENS_URL)).andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(0));
        session("admin", delete(TOKENS_URL + "/" + id)).andExpect(status().isNotFound())
                .andExpect(message("Token id=" + id + " not found"));

        token(token, get(DATASET_URL)).andExpect(status().isOk());
    }

    @Test
    public void nameOfTheToken() throws Exception {
        createUser("anna");

        create("admin", " ").andExpect(status().isBadRequest()).andExpect(message("name: must not be blank"));
        session("admin", json(post(TOKENS_URL), "{}")).andExpect(status().isBadRequest())
                .andExpect(message("name: must not be blank"));
        create("admin", "a".repeat(101)).andExpect(status().isBadRequest())
                .andExpect(message("name: must have 100 characters at most"));
        create("admin", "a".repeat(100)).andExpect(status().isCreated());

        create("admin", "agent").andExpect(status().isCreated());
        create("admin", "agent").andExpect(status().isConflict())
                .andExpect(message("You already have a token with this name"));
        create("anna", "agent").andExpect(status().isCreated());
    }

    private AbstractMockHttpServletRequestBuilder<?> listOfTools() {
        return json(post("/mcp"), "{\"jsonrpc\":\"2.0\",\"id\":1,\"method\":\"tools/list\"}")
                .accept(MediaType.APPLICATION_JSON, MediaType.TEXT_EVENT_STREAM);
    }

    private String createToken(String username, String name, String... options) throws Exception {
        return JsonPath.read(create(username, name, options).andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString(), "$.token");
    }

    /** The options are more fields of the request. */
    private ResultActions create(String username, String name, String... options) throws Exception {
        String body = "{\"name\":\"" + name + "\"";
        for (String option : options) {
            body += "," + option;
        }
        return session(username, json(post(TOKENS_URL), body + "}"));
    }

    private ResultMatcher expiresAfter(int days) {
        return result -> {
            String answer = result.getResponse().getContentAsString();
            Instant createdAt = Instant.parse(JsonPath.read(answer, "$.createdAt"));
            assertThat(Instant.parse(JsonPath.read(answer, "$.expiresAt")))
                    .isCloseTo(createdAt.plus(Duration.ofDays(days)), within(1, ChronoUnit.MINUTES));
        };
    }

    private void assertForbidden(String token, List<String> requests) throws Exception {
        for (String request : requests) {
            String[] parts = request.split(" ");
            int status = token(token, json(request(HttpMethod.valueOf(parts[0]), parts[1]), "{}"))
                    .andReturn().getResponse().getStatus();
            assertEquals(403, status, request);
        }
    }

    private Integer createUser(String username) throws Exception {
        return created(adminSession(), json(post(USERS_URL),
                "{\"username\":\"" + username + "\",\"password\":\"secret\",\"role\":\"USER\",\"enabled\":true}"));
    }

    private void changeUser(Integer id, String username, boolean enabled) throws Exception {
        session("admin", json(put(USERS_URL + "/" + id),
                "{\"username\":\"" + username + "\",\"role\":\"USER\",\"enabled\":" + enabled + "}")).andExpect(status().isOk());
    }

    private Integer createDataset() throws Exception {
        return created(adminSession(), json(post(DATASET_URL), "{\"name\":\"photos\"}"));
    }

    private Integer createFavorite(Integer datasetId, String username) throws Exception {
        String url = DATASET_URL + "/" + datasetId + "/item";
        Integer itemId = created(adminSession(), upload(url));
        created(adminSession(), json(post(url + "/" + itemId + "/tag"),
                "{\"name\":\"favorite\",\"value\":\"" + username + "\"}"));
        return itemId;
    }

    private AbstractMockHttpServletRequestBuilder<?> upload(String url) throws Exception {
        return multipart(url).file(new MockMultipartFile("file", "IMG_VALID.jpg", "image/jpg",
                new ClassPathResource("images/IMG_VALID.jpg").getContentAsByteArray()));
    }

    /** The identifier of what the request creates. */
    private Integer created(String token, AbstractMockHttpServletRequestBuilder<?> request) throws Exception {
        return JsonPath.read(token(token, request).andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString(), "$.id");
    }

    private List<Integer> ids(String username, String url, String path) throws Exception {
        return JsonPath.read(session(username, get(url)).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString(), path);
    }

    private String adminSession() {
        return jwtService.generateToken("admin", "ADMIN");
    }

    private ResultActions session(String username, AbstractMockHttpServletRequestBuilder<?> request) throws Exception {
        return token(jwtService.generateToken(username, "admin".equals(username) ? "ADMIN" : "USER"), request);
    }

    private ResultActions token(String token, AbstractMockHttpServletRequestBuilder<?> request) throws Exception {
        return mvc.perform(request.header(HttpHeaders.AUTHORIZATION, "Bearer " + token));
    }

    private AbstractMockHttpServletRequestBuilder<?> json(AbstractMockHttpServletRequestBuilder<?> request, String body) {
        return request.contentType(MediaType.APPLICATION_JSON).content(body);
    }

    private ResultMatcher message(String message) {
        return jsonPath("$.message").value(message);
    }

}
