
package com.devtrack.integration;

import com.jayway.jsonpath.JsonPath;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;

import org.springframework.jdbc.core.JdbcTemplate;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;

import java.time.Duration;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class ReleaseBlockingDefectApiIntegrationTest {

    // ==========================================
    // EXISTING DEVELOPMENT FIXTURES
    // ==========================================

    private static final String MANAGER_EMAIL = "project.manager@example.com";

    private static final String DEVELOPER_EMAIL = "devtrack.test@example.com";

    private static final String RELEASE_ONE = "/api/projects/1/releases/1/readiness/blockers";

    private static final String RELEASE_TWO = "/api/projects/1/releases/2/readiness/blockers";

    private static final String RELEASE_THREE = "/api/projects/1/releases/3/readiness/blockers";

    private static final String RELEASE_ONE_SUMMARY = "/api/projects/1/releases/1/readiness";

    // ==========================================
    // SPRING DEPENDENCIES
    // ==========================================

    @LocalServerPort
    private int port;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    private HttpClient client;

    private String managerToken;

    private String developerToken;

    // ==========================================
    // INITIALIZE REAL HTTP TEST CLIENT
    // ==========================================

    @BeforeAll
    void setUp() throws Exception {

        client = HttpClient.newBuilder()
                .connectTimeout(
                        Duration.ofSeconds(5))
                .build();

        managerToken = login(
                MANAGER_EMAIL,
                requiredEnvironmentVariable(
                        "DEVTRACK_TEST_PM_PASSWORD"));

        developerToken = login(
                DEVELOPER_EMAIL,
                requiredEnvironmentVariable(
                        "DEVTRACK_TEST_DEV_PASSWORD"));

        assertFalse(managerToken.isBlank());
        assertFalse(developerToken.isBlank());
    }

    // ==========================================
    // READ TEST PASSWORD FROM ENVIRONMENT
    // ==========================================

    private String requiredEnvironmentVariable(
            String name) {

        String value = System.getenv(name);

        if (value == null || value.isBlank()) {

            throw new IllegalStateException(
                    "Missing test environment variable: "
                            + name);
        }

        return value;
    }

    // ==========================================
    // SERVER BASE URL
    // ==========================================

    private String baseUrl() {

        return "http://127.0.0.1:" + port;
    }

    // ==========================================
    // ACTUAL JWT LOGIN
    // ==========================================

    private String login(
            String email,
            String password) throws Exception {

        String body = """
                {
                  "email": "%s",
                  "password": "%s"
                }
                """.formatted(email, password);

        HttpRequest request = HttpRequest.newBuilder()
                .uri(
                        URI.create(
                                baseUrl()
                                        + "/api/auth/login"))
                .timeout(
                        Duration.ofSeconds(10))
                .header(
                        "Content-Type",
                        "application/json")
                .POST(
                        HttpRequest.BodyPublishers
                                .ofString(body))
                .build();

        HttpResponse<String> response = client.send(
                request,
                HttpResponse.BodyHandlers
                        .ofString());

        assertEquals(
                200,
                response.statusCode(),
                "Login failed for " + email);

        String token = JsonPath.read(
                response.body(),
                "$.accessToken");

        assertNotNull(token);

        return token;
    }

    // ==========================================
    // HTTP GET HELPER
    // ==========================================

    private HttpResponse<String> get(
            String path,
            String token) throws Exception {

        HttpRequest.Builder builder = HttpRequest.newBuilder()
                .uri(
                        URI.create(
                                baseUrl() + path))
                .timeout(
                        Duration.ofSeconds(10))
                .header(
                        "Accept",
                        "application/json")
                .GET();

        if (token != null) {

            builder.header(
                    "Authorization",
                    "Bearer " + token);
        }

        return client.send(
                builder.build(),
                HttpResponse.BodyHandlers
                        .ofString());
    }

    // ==========================================
    // JSON HELPERS
    // ==========================================

    private long number(
            String json,
            String path) {

        Number value = JsonPath.read(
                json,
                path);

        return value.longValue();
    }

    private String string(
            String json,
            String path) {

        return JsonPath.read(
                json,
                path);
    }

    private boolean bool(
            String json,
            String path) {

        Boolean value = JsonPath.read(
                json,
                path);

        return value;
    }

    private List<?> content(
            String json) {

        return JsonPath.read(
                json,
                "$.content");
    }

    // ==========================================
    // TEST 1 — MANAGER READS REAL BLOCKER
    // ==========================================

    @Test
    void managerGetsReleaseOneBlockingDefect()
            throws Exception {

        HttpResponse<String> response = get(
                RELEASE_ONE,
                managerToken);

        assertEquals(
                200,
                response.statusCode());

        String json = response.body();

        assertEquals(
                1L,
                number(json, "$.totalElements"));

        assertEquals(
                1L,
                number(json, "$.totalPages"));

        assertEquals(
                1,
                content(json).size());

        assertEquals(
                312L,
                number(
                        json,
                        "$.content[0].defectId"));

        assertEquals(
                "Audit history verification defect",
                string(
                        json,
                        "$.content[0].title"));

        assertEquals(
                "IN_PROGRESS",
                string(
                        json,
                        "$.content[0].status"));

        assertEquals(
                "MEDIUM",
                string(
                        json,
                        "$.content[0].priority"));

        assertEquals(
                1L,
                number(
                        json,
                        "$.content[0].assignedToId"));

        assertEquals(
                "DevTrack Test Developer",
                string(
                        json,
                        "$.content[0].assignedToName"));

        assertNotNull(
                string(
                        json,
                        "$.content[0].linkedAt"));
    }

    // ==========================================
    // TEST 2 — RELEASED VERSION HAS NO BLOCKERS
    // ==========================================

    @Test
    void releasedVersionReturnsEmptyBlockerPage()
            throws Exception {

        HttpResponse<String> response = get(
                RELEASE_TWO,
                managerToken);

        assertEquals(
                200,
                response.statusCode());

        assertEquals(
                0L,
                number(
                        response.body(),
                        "$.totalElements"));

        assertTrue(
                content(response.body()).isEmpty());
    }

    // ==========================================
    // TEST 3 — CANCELLED VERSION HAS NO BLOCKERS
    // ==========================================

    @Test
    void cancelledVersionReturnsEmptyBlockerPage()
            throws Exception {

        HttpResponse<String> response = get(
                RELEASE_THREE,
                managerToken);

        assertEquals(
                200,
                response.statusCode());

        assertEquals(
                0L,
                number(
                        response.body(),
                        "$.totalElements"));

        assertTrue(
                content(response.body()).isEmpty());
    }

    // ==========================================
    // TEST 4 — DEVELOPER JWT ACCESS
    // ==========================================

    @Test
    void developerCanReadReleaseBlockers()
            throws Exception {

        HttpResponse<String> response = get(
                RELEASE_ONE,
                developerToken);

        assertEquals(
                200,
                response.statusCode());

        assertEquals(
                312L,
                number(
                        response.body(),
                        "$.content[0].defectId"));
    }

    // ==========================================
    // TEST 5 — MISSING JWT
    // ==========================================

    @Test
    void missingJwtReturns401()
            throws Exception {

        HttpResponse<String> response = get(
                RELEASE_ONE,
                null);

        assertEquals(
                401,
                response.statusCode());
    }

    // ==========================================
    // TEST 6 — INVALID JWT
    // ==========================================

    @Test
    void invalidJwtReturns401()
            throws Exception {

        HttpResponse<String> response = get(
                RELEASE_ONE,
                "invalid.jwt.signature");

        assertEquals(
                401,
                response.statusCode());
    }

    // ==========================================
    // TEST 7 — NONEXISTENT RELEASE
    // ==========================================

    @Test
    void missingReleaseReturns404()
            throws Exception {

        HttpResponse<String> response = get(
                "/api/projects/1/releases/999999999/readiness/blockers",
                managerToken);

        assertEquals(
                404,
                response.statusCode());
    }

    // ==========================================
    // TEST 8 — NONEXISTENT PROJECT
    // ==========================================

    @Test
    void missingProjectReturns404()
            throws Exception {

        HttpResponse<String> response = get(
                "/api/projects/999999999/releases/1/readiness/blockers",
                managerToken);

        assertEquals(
                404,
                response.statusCode());
    }

    // ==========================================
    // TEST 9 — INVALID RELEASE ID
    // ==========================================

    @Test
    void zeroReleaseIdReturns404()
            throws Exception {

        HttpResponse<String> response = get(
                "/api/projects/1/releases/0/readiness/blockers",
                managerToken);

        assertEquals(
                404,
                response.statusCode());
    }

    // ==========================================
    // TEST 10 — NEGATIVE PAGE
    // ==========================================

    @Test
    void negativePageReturns400()
            throws Exception {

        HttpResponse<String> response = get(
                RELEASE_ONE + "?page=-1",
                managerToken);

        assertEquals(
                400,
                response.statusCode());
    }

    // ==========================================
    // TEST 11 — ZERO PAGE SIZE
    // ==========================================

    @Test
    void zeroPageSizeReturns400()
            throws Exception {

        HttpResponse<String> response = get(
                RELEASE_ONE + "?size=0",
                managerToken);

        assertEquals(
                400,
                response.statusCode());
    }

    // ==========================================
    // TEST 12 — EXCESSIVE PAGE SIZE
    // ==========================================

    @Test
    void excessivePageSizeReturns400()
            throws Exception {

        HttpResponse<String> response = get(
                RELEASE_ONE + "?size=101",
                managerToken);

        assertEquals(
                400,
                response.statusCode());
    }

    // ==========================================
    // TEST 13 — SECOND PAGE
    // ==========================================

    @Test
    void secondPageIsEmptyButRetainsTotalCount()
            throws Exception {

        HttpResponse<String> response = get(
                RELEASE_ONE
                        + "?page=1&size=1",
                managerToken);

        assertEquals(
                200,
                response.statusCode());

        String json = response.body();

        assertEquals(
                1L,
                number(json, "$.totalElements"));

        assertEquals(
                1L,
                number(json, "$.number"));

        assertTrue(
                content(json).isEmpty());
    }

    // ==========================================
    // TEST 14 — SUMMARY AND BLOCKER COUNT AGREE
    // ==========================================

    @Test
    void blockingCountMatchesReadinessSummary()
            throws Exception {

        HttpResponse<String> blockerResponse = get(
                RELEASE_ONE,
                managerToken);

        HttpResponse<String> summaryResponse = get(
                RELEASE_ONE_SUMMARY,
                managerToken);

        assertEquals(
                200,
                blockerResponse.statusCode());

        assertEquals(
                200,
                summaryResponse.statusCode());

        long blockerCount = number(
                blockerResponse.body(),
                "$.totalElements");

        long summaryBlocking = number(
                summaryResponse.body(),
                "$.blockingDefects");

        assertEquals(
                summaryBlocking,
                blockerCount);

        assertFalse(
                bool(
                        summaryResponse.body(),
                        "$.qualityGatePassed"));

        Long databaseCount = jdbcTemplate.queryForObject(
                """
                        SELECT COUNT(*)
                        FROM release_defects rd
                        JOIN defects d
                          ON d.id = rd.defect_id
                        WHERE rd.release_id = 1
                          AND d.status NOT IN (
                              'VERIFIED',
                              'CLOSED',
                              'REJECTED'
                          )
                        """,
                Long.class);

        assertNotNull(databaseCount);

        assertEquals(
                databaseCount.longValue(),
                blockerCount);
    }

    // ==========================================
    // TEST 15 — GET MUST NOT CHANGE DATABASE
    // ==========================================

    @Test
    void readingBlockersDoesNotMutateDatabase()
            throws Exception {

        Long versionBefore = jdbcTemplate.queryForObject(
                """
                        SELECT version
                        FROM project_releases
                        WHERE id = 1
                        """,
                Long.class);

        String defectStatusBefore = jdbcTemplate.queryForObject(
                """
                        SELECT status
                        FROM defects
                        WHERE id = 312
                        """,
                String.class);

        Long associationCountBefore = jdbcTemplate.queryForObject(
                """
                        SELECT COUNT(*)
                        FROM release_defects
                        WHERE release_id = 1
                        """,
                Long.class);

        HttpResponse<String> response = get(
                RELEASE_ONE,
                managerToken);

        assertEquals(
                200,
                response.statusCode());

        Long versionAfter = jdbcTemplate.queryForObject(
                """
                        SELECT version
                        FROM project_releases
                        WHERE id = 1
                        """,
                Long.class);

        String defectStatusAfter = jdbcTemplate.queryForObject(
                """
                        SELECT status
                        FROM defects
                        WHERE id = 312
                        """,
                String.class);

        Long associationCountAfter = jdbcTemplate.queryForObject(
                """
                        SELECT COUNT(*)
                        FROM release_defects
                        WHERE release_id = 1
                        """,
                Long.class);

        assertEquals(
                versionBefore,
                versionAfter);

        assertEquals(
                defectStatusBefore,
                defectStatusAfter);

        assertEquals(
                associationCountBefore,
                associationCountAfter);
    }
}
