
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

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class ReleaseReadinessApiIntegrationTest {

    // ==========================================
    // VERIFIED LOCAL TEST ACCOUNTS
    // ==========================================

    private static final String MANAGER_EMAIL = "project.manager@example.com";

    private static final String MANAGER_PASSWORD =
            System.getenv().getOrDefault(
                    "DEVTRACK_TEST_PM_PASSWORD",
                    "DevTrackPMTest2026!");

    private static final String DEVELOPER_EMAIL = "devtrack.test@example.com";

    private static final String DEVELOPER_PASSWORD =
            System.getenv().getOrDefault(
                    "DEVTRACK_TEST_DEV_PASSWORD",
                    "DevTrackTest2026!");

    // ==========================================
    // EXISTING RELEASE FIXTURES
    // ==========================================

    private static final String RELEASE_1 = "/api/projects/1/releases/1/readiness";

    private static final String RELEASE_2 = "/api/projects/1/releases/2/readiness";

    private static final String RELEASE_3 = "/api/projects/1/releases/3/readiness";

    private static final String MISSING_RELEASE = "/api/projects/1/releases/999999999/readiness";

    private static final String MISSING_PROJECT = "/api/projects/999999999/releases/1/readiness";

    @LocalServerPort
    private int port;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    private HttpClient httpClient;

    private String managerToken;
    private String developerToken;

    // ==========================================
    // START REAL HTTP TEST CLIENT
    // ==========================================

    @BeforeAll
    void setUp() throws Exception {

        httpClient = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(5))
                .build();

        // Login requests are sent to the real
        // Spring Boot application.
        //
        // The returned JWTs are then verified
        // by the normal security filter chain.

        managerToken = login(
                MANAGER_EMAIL,
                MANAGER_PASSWORD);

        developerToken = login(
                DEVELOPER_EMAIL,
                DEVELOPER_PASSWORD);

        assertNotNull(managerToken);
        assertNotNull(developerToken);

        assertFalse(managerToken.isBlank());
        assertFalse(developerToken.isBlank());
    }

    // ==========================================
    // BASE URL
    // ==========================================

    private String baseUrl() {

        return "http://localhost:" + port;
    }

    // ==========================================
    // REAL JWT LOGIN
    // ==========================================

    private String login(
            String email,
            String password) throws Exception {

        String json = """
                {
                  "email": "%s",
                  "password": "%s"
                }
                """.formatted(email, password);

        HttpRequest request = HttpRequest.newBuilder()
                .uri(
                        URI.create(
                                baseUrl() + "/api/auth/login"))
                .timeout(Duration.ofSeconds(10))
                .header(
                        "Content-Type",
                        "application/json")
                .POST(
                        HttpRequest.BodyPublishers
                                .ofString(json))
                .build();

        HttpResponse<String> response = httpClient.send(
                request,
                HttpResponse.BodyHandlers
                        .ofString());

        assertEquals(
                200,
                response.statusCode(),
                "Test account login failed for "
                        + email
                        + ". Verify the existing local fixture.");

        String token = JsonPath.read(
                response.body(),
                "$.accessToken");

        assertNotNull(token);
        assertFalse(token.isBlank());

        return token;
    }

    // ==========================================
    // HTTP GET HELPER
    // ==========================================

    private HttpResponse<String> get(
            String path,
            String bearerToken) throws Exception {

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

        if (bearerToken != null) {

            builder.header(
                    "Authorization",
                    "Bearer " + bearerToken);
        }

        return httpClient.send(
                builder.build(),
                HttpResponse.BodyHandlers
                        .ofString());
    }

    // ==========================================
    // JSON FIELD HELPERS
    // ==========================================

    private long number(
            String json,
            String jsonPath) {

        Number value = JsonPath.read(
                json,
                jsonPath);

        return value.longValue();
    }

    private boolean bool(
            String json,
            String jsonPath) {

        Boolean value = JsonPath.read(
                json,
                jsonPath);

        return value;
    }

    private String string(
            String json,
            String jsonPath) {

        return JsonPath.read(
                json,
                jsonPath);
    }

    // ==========================================
    // TEST 1
    // MANAGER READS BLOCKED RELEASE
    // ==========================================

    @Test
    void managerSeesBlockingDefectOnReleaseOne()
            throws Exception {

        HttpResponse<String> response = get(
                RELEASE_1,
                managerToken);

        assertEquals(
                200,
                response.statusCode());

        String json = response.body();

        assertEquals(
                1L,
                number(json, "$.projectId"));

        assertEquals(
                1L,
                number(json, "$.releaseId"));

        assertEquals(
                "DRAFT",
                string(json, "$.releaseStatus"));

        assertEquals(
                1L,
                number(json, "$.totalLinkedDefects"));

        assertEquals(
                0L,
                number(json, "$.readyDefects"));

        assertEquals(
                1L,
                number(json, "$.blockingDefects"));

        assertFalse(
                bool(json, "$.qualityGatePassed"));

        assertFalse(
                bool(json, "$.eligibleForFinalization"));
    }

    // ==========================================
    // TEST 2
    // ALREADY RELEASED VERSION
    // ==========================================

    @Test
    void releasedVersionPassesQualityGateButIsNotEligible()
            throws Exception {

        HttpResponse<String> response = get(
                RELEASE_2,
                managerToken);

        assertEquals(
                200,
                response.statusCode());

        String json = response.body();

        assertEquals(
                "RELEASED",
                string(json, "$.releaseStatus"));

        assertEquals(
                0L,
                number(json, "$.totalLinkedDefects"));

        assertEquals(
                0L,
                number(json, "$.blockingDefects"));

        assertTrue(
                bool(json, "$.qualityGatePassed"));

        assertFalse(
                bool(json, "$.eligibleForFinalization"));
    }

    // ==========================================
    // TEST 3
    // CANCELLED VERSION
    // ==========================================

    @Test
    void cancelledReleaseIsNotEligible()
            throws Exception {

        HttpResponse<String> response = get(
                RELEASE_3,
                managerToken);

        assertEquals(
                200,
                response.statusCode());

        String json = response.body();

        assertEquals(
                "CANCELLED",
                string(json, "$.releaseStatus"));

        assertFalse(
                bool(json, "$.eligibleForFinalization"));
    }

    // ==========================================
    // TEST 4
    // DEVELOPER CAN READ READINESS
    // ==========================================

    @Test
    void developerCanReadProjectReleaseReadiness()
            throws Exception {

        HttpResponse<String> response = get(
                RELEASE_1,
                developerToken);

        assertEquals(
                200,
                response.statusCode());

        String json = response.body();

        assertEquals(
                1L,
                number(json, "$.releaseId"));

        assertEquals(
                1L,
                number(json, "$.blockingDefects"));
    }

    // ==========================================
    // TEST 5
    // NO JWT
    // ==========================================

    @Test
    void missingJwtReturns401()
            throws Exception {

        HttpResponse<String> response = get(
                RELEASE_1,
                null);

        assertEquals(
                401,
                response.statusCode());
    }

    // ==========================================
    // TEST 6
    // INVALID JWT
    // ==========================================

    @Test
    void invalidBearerTokenReturns401()
            throws Exception {

        HttpResponse<String> response = get(
                RELEASE_1,
                "invalid.jwt.signature");

        assertEquals(
                401,
                response.statusCode());
    }

    // ==========================================
    // TEST 7
    // MISSING RELEASE
    // ==========================================

    @Test
    void nonexistentReleaseReturns404()
            throws Exception {

        HttpResponse<String> response = get(
                MISSING_RELEASE,
                managerToken);

        assertEquals(
                404,
                response.statusCode());
    }

    // ==========================================
    // TEST 8
    // MISSING PROJECT
    // ==========================================

    @Test
    void nonexistentProjectReturns404()
            throws Exception {

        HttpResponse<String> response = get(
                MISSING_PROJECT,
                managerToken);

        assertEquals(
                404,
                response.statusCode());
    }

    // ==========================================
    // TEST 9
    // INVALID RELEASE ID
    // ==========================================

    @Test
    void invalidReleaseIdReturns404()
            throws Exception {

        HttpResponse<String> response = get(
                "/api/projects/1/releases/0/readiness",
                managerToken);

        assertEquals(
                404,
                response.statusCode());
    }

    // ==========================================
    // TEST 10
    // HTTP COUNTS MATCH ACTUAL POSTGRESQL
    // ==========================================

    @Test
    void readinessCountsMatchRealDatabase()
            throws Exception {

        Long actualTotal = jdbcTemplate.queryForObject(
                """
                        SELECT COUNT(*)
                        FROM release_defects
                        WHERE release_id = 1
                        """,
                Long.class);

        Long actualBlocking = jdbcTemplate.queryForObject(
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

        assertNotNull(actualTotal);
        assertNotNull(actualBlocking);

        HttpResponse<String> response = get(
                RELEASE_1,
                managerToken);

        assertEquals(
                200,
                response.statusCode());

        String json = response.body();

        assertEquals(
                actualTotal.longValue(),
                number(json, "$.totalLinkedDefects"));

        assertEquals(
                actualBlocking.longValue(),
                number(json, "$.blockingDefects"));

        assertEquals(
                actualTotal - actualBlocking,
                number(json, "$.readyDefects"));
    }

    // ==========================================
    // TEST 11
    // READINESS ENDPOINT DOES NOT MUTATE DATA
    // ==========================================

    @Test
    void readinessRequestDoesNotChangeReleaseOrDefect()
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

        Long linksBefore = jdbcTemplate.queryForObject(
                """
                        SELECT COUNT(*)
                        FROM release_defects
                        WHERE release_id = 1
                        """,
                Long.class);

        HttpResponse<String> response = get(
                RELEASE_1,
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

        Long linksAfter = jdbcTemplate.queryForObject(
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
                linksBefore,
                linksAfter);
    }
}
