package org.atypical.carabassa.web;

import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.lang.management.ManagementFactory;
import java.nio.charset.StandardCharsets;
import java.security.KeyPair;
import java.time.Instant;
import java.util.Date;
import java.util.List;

import org.atypical.carabassa.security.service.JwtService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import com.jayway.jsonpath.JsonPath;
import com.sun.management.ThreadMXBean;

import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;

/**
 * Checks the API with authentication enabled, through the real JWT filter and
 * security rules.
 */
@SpringBootTest(properties = {
        "carabassa.auth.enabled=true",
        "carabassa.auth.jwt.secret=" + JwtAuthenticationIT.SECRET,
        "spring.datasource.url=jdbc:h2:mem:jwt;DB_CLOSE_ON_EXIT=FALSE"
})
@AutoConfigureMockMvc
public class JwtAuthenticationIT {

    static final String SECRET = "jwtAuthenticationITSecretOnlyForTestsThatIsLongEnoughForHmacSha256";

    private static final String DATASET_URL = "/api/dataset";
    private static final String USERS_URL = "/api/auth/users";
    private static final int BIG_CLAIM_LENGTH = 20_000_000;
    private static final long MAX_ALLOCATED_BYTES = 20L * 1024 * 1024;

    @Autowired
    private MockMvc mvc;

    @Autowired
    private JwtService jwtService;

    @Test
    public void validTokenIsAccepted() throws Exception {
        String token = jwtService.generateToken("admin", "ADMIN");

        mvc.perform(get(DATASET_URL).header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isOk());
    }

    @Test
    public void tokenOfDisabledUserIsRejected() throws Exception {
        Integer userId = createUser("reader", "USER");
        String token = jwtService.generateToken("reader", "USER");
        mvc.perform(get(DATASET_URL).header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isOk());

        saveUser(put(USERS_URL + "/" + userId), "reader", "USER", false).andExpect(status().isOk());

        mvc.perform(get(DATASET_URL).header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isUnauthorized());
    }

    @Test
    public void lastActiveAdminCannotBeDisabled() throws Exception {
        Integer otherAdminId = createUser("other", "ADMIN");
        saveUser(put(USERS_URL + "/" + otherAdminId), "other", "ADMIN", false).andExpect(status().isOk());

        saveUser(put(USERS_URL + "/" + adminId()), "admin", "ADMIN", false).andExpect(status().isConflict());
        saveUser(put(USERS_URL + "/" + adminId()), "admin", "USER", true).andExpect(status().isConflict());

        saveUser(put(USERS_URL + "/" + otherAdminId), "other", "ADMIN", true).andExpect(status().isOk());
        saveUser(put(USERS_URL + "/" + otherAdminId), "other", "ADMIN", false).andExpect(status().isOk());
    }

    @Test
    public void lastActiveAdminCannotBeDeleted() throws Exception {
        Integer soleAdminId = createUser("soleadmin", "ADMIN");
        Integer idleAdminId = createUser("idleadmin", "ADMIN");
        saveUser(put(USERS_URL + "/" + idleAdminId), "idleadmin", "ADMIN", false).andExpect(status().isOk());
        // The bootstrap admin is disabled, so soleadmin is the only active admin
        Integer bootstrapId = adminId();
        saveUser(put(USERS_URL + "/" + bootstrapId), "admin", "ADMIN", false).andExpect(status().isOk());
        // The disabled bootstrap admin token is rejected, so act as soleadmin
        String soleToken = "Bearer " + jwtService.generateToken("soleadmin", "ADMIN");

        mvc.perform(delete(USERS_URL + "/" + soleAdminId).header(HttpHeaders.AUTHORIZATION, soleToken))
                .andExpect(status().isConflict());

        // A disabled admin does not count, so it can be deleted
        mvc.perform(delete(USERS_URL + "/" + idleAdminId).header(HttpHeaders.AUTHORIZATION, soleToken))
                .andExpect(status().is2xxSuccessful());

        mvc.perform(put(USERS_URL + "/" + bootstrapId).header(HttpHeaders.AUTHORIZATION, soleToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"username\":\"admin\",\"password\":\"secret\",\"role\":\"ADMIN\",\"enabled\":true}"))
                .andExpect(status().isOk());
        mvc.perform(delete(USERS_URL + "/" + soleAdminId).header(HttpHeaders.AUTHORIZATION, soleToken))
                .andExpect(status().is2xxSuccessful());
    }

    @Test
    public void missingTokenIsRejected() throws Exception {
        mvc.perform(get(DATASET_URL)).andExpect(status().isUnauthorized());
    }

    @Test
    public void wrongTokenIsRejected() throws Exception {
        mvc.perform(get(DATASET_URL).header(HttpHeaders.AUTHORIZATION, "Bearer wrong"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    public void expiredTokenIsRejected() throws Exception {
        String token = Jwts.builder()
                .subject("admin")
                .expiration(Date.from(Instant.now().minusSeconds(1)))
                .signWith(Keys.hmacShaKeyFor(SECRET.getBytes(StandardCharsets.UTF_8)))
                .compact();

        mvc.perform(get(DATASET_URL).header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isUnauthorized());
    }

    @Test
    public void userWithoutPermissionIsForbidden() throws Exception {
        createUser("visitor", "USER");

        mvc.perform(get(USERS_URL)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + jwtService.generateToken("visitor", "USER")))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.message").value("Access Denied"))
                .andExpect(jsonPath("$.path").value(USERS_URL));
    }

    @Test
    public void wrongLoginGivesTheReason() throws Exception {
        mvc.perform(post("/api/auth/login")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"username\":\"nobody\",\"password\":\"secret\"}"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.message").value("Invalid username or password"));
    }

    // GHSA-j78m-9g88-c867: a compressed encrypted token must be rejected
    // before it is decompressed.
    @Test
    public void compressedEncryptedTokenIsRejectedWithoutDecompressing() throws Exception {
        KeyPair keyPair = Jwts.SIG.RS256.keyPair().build();
        String token = Jwts.builder()
                .subject("admin")
                .claim("big", "a".repeat(BIG_CLAIM_LENGTH))
                .compressWith(Jwts.ZIP.DEF)
                .encryptWith(keyPair.getPublic(), Jwts.KEY.RSA_OAEP_256, Jwts.ENC.A256GCM)
                .compact();

        ThreadMXBean threadMXBean = (ThreadMXBean) ManagementFactory.getThreadMXBean();
        long before = threadMXBean.getCurrentThreadAllocatedBytes();

        mvc.perform(get(DATASET_URL).header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isUnauthorized());

        long allocated = threadMXBean.getCurrentThreadAllocatedBytes() - before;
        assertTrue(allocated < MAX_ALLOCATED_BYTES,
                "The request allocated " + allocated + " bytes, the limit is " + MAX_ALLOCATED_BYTES);
    }

    private Integer createUser(String username, String role) throws Exception {
        return JsonPath.read(saveUser(post(USERS_URL), username, role, true).andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString(), "$.id");
    }

    private ResultActions saveUser(MockHttpServletRequestBuilder request, String username, String role, boolean enabled)
            throws Exception {
        return mvc.perform(request.header(HttpHeaders.AUTHORIZATION, adminToken())
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"username\":\"%s\",\"password\":\"secret\",\"role\":\"%s\",\"enabled\":%s}"
                        .formatted(username, role, enabled)));
    }

    private Integer adminId() throws Exception {
        List<Integer> ids = JsonPath.read(mvc.perform(get(USERS_URL).header(HttpHeaders.AUTHORIZATION, adminToken()))
                .andReturn().getResponse().getContentAsString(), "$[?(@.username == 'admin')].id");
        return ids.get(0);
    }

    private String adminToken() {
        return "Bearer " + jwtService.generateToken("admin", "ADMIN");
    }

}
