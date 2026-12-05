
package com.devtrack.controller;


import com.devtrack.repository.UserRepository;
import com.devtrack.config.SecurityConfig;
import com.devtrack.dto.comment.CreateDefectCommentRequest;
import com.devtrack.dto.comment.DefectCommentResponse;
import com.devtrack.dto.comment.UpdateDefectCommentRequest;
import com.devtrack.service.DefectCommentService;

import org.junit.jupiter.api.Test;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.web.server.ResponseStatusException;

import java.time.OffsetDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(DefectCommentController.class)
@Import(SecurityConfig.class)
@MockitoBean(types = UserRepository.class)
class DefectCommentControllerSecurityTest {

    // Test-only fixture for ActiveUserJwtFilter.
    @org.springframework.beans.factory.annotation.Autowired
    private com.devtrack.repository.UserRepository
            devtrackMvcActiveUserRepository;

    @org.junit.jupiter.api.BeforeEach
    void devtrackAllowActiveJwtUsersInMvcTests() {

        org.mockito.Mockito.lenient()
                .when(
                    devtrackMvcActiveUserRepository.findById(
                        org.mockito.ArgumentMatchers.anyLong()
                    )
                )
                .thenAnswer(invocation -> {

                    Long userId = invocation.getArgument(
                        0,
                        Long.class
                    );

                    com.devtrack.entity.AppUser user =
                            org.mockito.Mockito.mock(
                                com.devtrack.entity.AppUser.class
                            );

                    org.mockito.Mockito.lenient()
                            .when(user.isEnabled())
                            .thenReturn(true);

                    org.mockito.Mockito.lenient()
                            .when(user.getId())
                            .thenReturn(userId);

                    return java.util.Optional.of(user);
                });
    }


    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private DefectCommentService commentService;

    @MockitoBean
    private JwtDecoder jwtDecoder;

    private static final Long PROJECT_ID = 1L;
    private static final Long DEFECT_ID = 312L;
    private static final Long COMMENT_ID = 1L;
    private static final Long ACTOR_ID = 10L;

    private static final String BASE = "/api/projects/1/defects/312/comments";

    private static final String COMMENT_URL = BASE + "/1";

    private static final String CREATE_JSON = """
            {
              "body": "Test comment"
            }
            """;

    private static final String UPDATE_JSON = """
            {
              "body": "Updated comment",
              "expectedVersion": 1
            }
            """;

    // ==========================================
    // REQUEST HELPERS
    // ==========================================

    private MockHttpServletRequestBuilder authenticated(
            String subject,
            MockHttpServletRequestBuilder request) {
        return request.with(
                jwt().jwt(builder -> builder.subject(subject)));
    }

    private MockHttpServletRequestBuilder postAs(
            String subject,
            String body) {
        return authenticated(
                subject,
                post(BASE)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body));
    }

    private MockHttpServletRequestBuilder getAs(
            String subject,
            String url) {
        return authenticated(subject, get(url));
    }

    private MockHttpServletRequestBuilder putAs(
            String subject,
            String body) {
        return authenticated(
                subject,
                put(COMMENT_URL)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body));
    }

    private MockHttpServletRequestBuilder deleteAs(
            String subject,
            String version) {
        return authenticated(
                subject,
                delete(COMMENT_URL)
                        .param("expectedVersion", version));
    }

    // ==========================================
    // RESPONSE HELPERS
    // ==========================================

    private DefectCommentResponse response(
            String body,
            long version) {

        OffsetDateTime createdAt = OffsetDateTime.parse(
                "2026-12-02T14:51:08Z");

        OffsetDateTime updatedAt = OffsetDateTime.parse(
                "2026-12-02T14:58:30Z");

        return new DefectCommentResponse(
                COMMENT_ID,
                DEFECT_ID,
                ACTOR_ID,
                "Test Developer",
                body,
                createdAt,
                updatedAt,
                version > 0 ? updatedAt : null,
                null,
                version);
    }

    private Page<DefectCommentResponse> page(
            int pageNumber,
            int pageSize,
            long totalElements) {
        return new PageImpl<>(
                List.of(response("Test comment", 0)),
                PageRequest.of(pageNumber, pageSize),
                totalElements);
    }

    // ==========================================
    // MOCK ERROR HELPERS
    // ==========================================

    private ResponseStatusException error(
            HttpStatus status) {
        return new ResponseStatusException(
                status,
                "Request rejected by comment service");
    }

    private void stubCreateError(HttpStatus status) {

        when(commentService.createComment(
                eq(PROJECT_ID),
                eq(DEFECT_ID),
                any(CreateDefectCommentRequest.class),
                eq(ACTOR_ID))).thenThrow(error(status));
    }

    private void stubListError(
            HttpStatus status,
            int page,
            int size) {

        when(commentService.getDefectComments(
                PROJECT_ID,
                DEFECT_ID,
                page,
                size,
                ACTOR_ID)).thenThrow(error(status));
    }

    private void stubUpdateError(HttpStatus status) {

        when(commentService.updateComment(
                eq(PROJECT_ID),
                eq(DEFECT_ID),
                eq(COMMENT_ID),
                any(UpdateDefectCommentRequest.class),
                eq(ACTOR_ID))).thenThrow(error(status));
    }

    private void stubDeleteError(
            HttpStatus status,
            long version) {

        doThrow(error(status))
                .when(commentService)
                .deleteComment(
                        PROJECT_ID,
                        DEFECT_ID,
                        COMMENT_ID,
                        version,
                        ACTOR_ID);
    }

    // ==========================================
    // POST: CREATE COMMENT
    // ==========================================

    // 1. Successful creation

    @Test
    void createCommentReturns201() throws Exception {

        when(commentService.createComment(
                eq(PROJECT_ID),
                eq(DEFECT_ID),
                any(CreateDefectCommentRequest.class),
                eq(ACTOR_ID))).thenReturn(response("Test comment", 0));

        mockMvc.perform(postAs("10", CREATE_JSON))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(1))
                .andExpect(jsonPath("$.defectId").value(312))
                .andExpect(jsonPath("$.authorId").value(10))
                .andExpect(
                        jsonPath("$.authorName")
                                .value("Test Developer"))
                .andExpect(
                        jsonPath("$.body")
                                .value("Test comment"))
                .andExpect(jsonPath("$.version").value(0))
                .andExpect(
                        jsonPath("$.createdAt").isNotEmpty())
                .andExpect(
                        jsonPath("$.deletedAt").isEmpty());

        verify(commentService).createComment(
                eq(PROJECT_ID),
                eq(DEFECT_ID),
                argThat(request -> "Test comment".equals(request.body())),
                eq(ACTOR_ID));
    }

    // 2. Missing JWT

    @Test
    void createWithoutJwtReturns401() throws Exception {

        mockMvc.perform(
                post(BASE)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(CREATE_JSON))
                .andExpect(status().isUnauthorized());

        verifyNoInteractions(commentService);
    }

    // 3. Invalid JWT subject

    @Test
    void createWithInvalidJwtSubjectReturns401()
            throws Exception {

        mockMvc.perform(
                postAs("invalid-user", CREATE_JSON)).andExpect(status().isUnauthorized());

        verifyNoInteractions(commentService);
    }

    // 4. Missing request body

    @Test
    void createWithoutBodyReturns400() throws Exception {

        mockMvc.perform(
                postAs("10", "")).andExpect(status().isBadRequest());

        verifyNoInteractions(commentService);
    }

    // 5. Blank comment body

    @Test
    void createWithBlankBodyReturns400() throws Exception {

        mockMvc.perform(
                postAs("10", """
                        {"body": "   "}
                        """)).andExpect(status().isBadRequest());

        verifyNoInteractions(commentService);
    }

    // 6. Null comment body

    @Test
    void createWithNullBodyReturns400() throws Exception {

        mockMvc.perform(
                postAs("10", """
                        {"body": null}
                        """)).andExpect(status().isBadRequest());

        verifyNoInteractions(commentService);
    }

    // 7. Oversized comment body

    @Test
    void createWithOversizedBodyReturns400()
            throws Exception {

        String json = """
                {"body": "%s"}
                """.formatted("a".repeat(5001));

        mockMvc.perform(
                postAs("10", json)).andExpect(status().isBadRequest());

        verifyNoInteractions(commentService);
    }

    // 8. Malformed JSON

    @Test
    void createWithMalformedJsonReturns400()
            throws Exception {

        mockMvc.perform(
                postAs("10", "{\"body\":")).andExpect(status().isBadRequest());

        verifyNoInteractions(commentService);
    }

    // 9. Non-member rejected by service

    @Test
    void createAsNonMemberReturns404()
            throws Exception {

        stubCreateError(HttpStatus.NOT_FOUND);

        mockMvc.perform(
                postAs("10", CREATE_JSON)).andExpect(status().isNotFound());
    }

    // 10. Archived project

    @Test
    void createInArchivedProjectReturns409()
            throws Exception {

        stubCreateError(HttpStatus.CONFLICT);

        mockMvc.perform(
                postAs("10", CREATE_JSON)).andExpect(status().isConflict());
    }

    // 11. Invalid project path

    @Test
    void createWithNonNumericProjectIdReturns400()
            throws Exception {

        mockMvc.perform(
                authenticated(
                        "10",
                        post(
                                "/api/projects/abc/defects/312/comments")
                                .contentType(
                                        MediaType.APPLICATION_JSON)
                                .content(CREATE_JSON)))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(commentService);
    }

    // ==========================================
    // GET: LIST COMMENTS
    // ==========================================

    // 12. Successful listing

    @Test
    void listCommentsReturns200() throws Exception {

        when(commentService.getDefectComments(
                PROJECT_ID,
                DEFECT_ID,
                0,
                10,
                ACTOR_ID)).thenReturn(page(0, 10, 1));

        mockMvc.perform(
                getAs("10", BASE))
                .andExpect(status().isOk())
                .andExpect(
                        jsonPath("$.content[0].id").value(1))
                .andExpect(
                        jsonPath("$.content[0].defectId")
                                .value(312))
                .andExpect(
                        jsonPath("$.content[0].authorName")
                                .value("Test Developer"))
                .andExpect(
                        jsonPath("$.totalElements").value(1))
                .andExpect(
                        jsonPath("$.number").value(0))
                .andExpect(
                        jsonPath("$.size").value(10));

        verify(commentService).getDefectComments(
                PROJECT_ID,
                DEFECT_ID,
                0,
                10,
                ACTOR_ID);
    }

    // 13. Custom pagination

    @Test
    void listCommentsForwardsPagination()
            throws Exception {

        when(commentService.getDefectComments(
                PROJECT_ID,
                DEFECT_ID,
                1,
                2,
                ACTOR_ID)).thenReturn(page(1, 2, 3));

        mockMvc.perform(
                getAs("10", BASE + "?page=1&size=2"))
                .andExpect(status().isOk())
                .andExpect(
                        jsonPath("$.number").value(1))
                .andExpect(
                        jsonPath("$.size").value(2))
                .andExpect(
                        jsonPath("$.totalElements").value(3))
                .andExpect(
                        jsonPath("$.totalPages").value(2));

        verify(commentService).getDefectComments(
                PROJECT_ID,
                DEFECT_ID,
                1,
                2,
                ACTOR_ID);
    }

    // 14. Empty listing

    @Test
    void emptyCommentListReturns200() throws Exception {

        when(commentService.getDefectComments(
                PROJECT_ID,
                DEFECT_ID,
                0,
                10,
                ACTOR_ID)).thenReturn(
                        Page.empty(PageRequest.of(0, 10)));

        mockMvc.perform(
                getAs("10", BASE))
                .andExpect(status().isOk())
                .andExpect(
                        jsonPath("$.content").isEmpty())
                .andExpect(
                        jsonPath("$.totalElements").value(0));
    }

    // 15. Missing JWT

    @Test
    void listWithoutJwtReturns401() throws Exception {

        mockMvc.perform(
                get(BASE)).andExpect(status().isUnauthorized());

        verifyNoInteractions(commentService);
    }

    // 16. Invalid JWT subject

    @Test
    void listWithInvalidJwtSubjectReturns401()
            throws Exception {

        mockMvc.perform(
                getAs("invalid", BASE)).andExpect(status().isUnauthorized());

        verifyNoInteractions(commentService);
    }

    // 17. Non-numeric page

    @Test
    void listWithNonNumericPageReturns400()
            throws Exception {

        mockMvc.perform(
                getAs("10", BASE + "?page=abc")).andExpect(status().isBadRequest());

        verifyNoInteractions(commentService);
    }

    // 18. Non-numeric size

    @Test
    void listWithNonNumericSizeReturns400()
            throws Exception {

        mockMvc.perform(
                getAs("10", BASE + "?size=abc")).andExpect(status().isBadRequest());

        verifyNoInteractions(commentService);
    }

    // 19. Non-member project access

    @Test
    void listAsNonMemberReturns404() throws Exception {

        stubListError(
                HttpStatus.NOT_FOUND,
                0,
                10);

        mockMvc.perform(
                getAs("10", BASE)).andExpect(status().isNotFound());
    }

    // 20. Missing or wrong-project defect

    @Test
    void listForMissingDefectReturns404()
            throws Exception {

        stubListError(
                HttpStatus.NOT_FOUND,
                0,
                10);

        mockMvc.perform(
                getAs("10", BASE)).andExpect(status().isNotFound());
    }

    // 21. Invalid page size

    @Test
    void listWithExcessiveSizeReturns400()
            throws Exception {

        stubListError(
                HttpStatus.BAD_REQUEST,
                0,
                101);

        mockMvc.perform(
                getAs("10", BASE + "?size=101")).andExpect(status().isBadRequest());

        verify(commentService).getDefectComments(
                PROJECT_ID,
                DEFECT_ID,
                0,
                101,
                ACTOR_ID);
    }

    // ==========================================
    // PUT: UPDATE COMMENT
    // ==========================================

    // 22. Successful update

    @Test
    void updateOwnCommentReturns200() throws Exception {

        when(commentService.updateComment(
                eq(PROJECT_ID),
                eq(DEFECT_ID),
                eq(COMMENT_ID),
                any(UpdateDefectCommentRequest.class),
                eq(ACTOR_ID))).thenReturn(
                        response("Updated comment", 2));

        mockMvc.perform(
                putAs("10", UPDATE_JSON))
                .andExpect(status().isOk())
                .andExpect(
                        jsonPath("$.body")
                                .value("Updated comment"))
                .andExpect(
                        jsonPath("$.version").value(2))
                .andExpect(
                        jsonPath("$.editedAt").isNotEmpty());

        verify(commentService).updateComment(
                eq(PROJECT_ID),
                eq(DEFECT_ID),
                eq(COMMENT_ID),
                argThat(request -> "Updated comment".equals(request.body())
                        && Long.valueOf(1L).equals(
                                request.expectedVersion())),
                eq(ACTOR_ID));
    }

    // 23. Missing JWT

    @Test
    void updateWithoutJwtReturns401() throws Exception {

        mockMvc.perform(
                put(COMMENT_URL)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(UPDATE_JSON))
                .andExpect(status().isUnauthorized());

        verifyNoInteractions(commentService);
    }

    // 24. Invalid JWT

    @Test
    void updateWithInvalidJwtSubjectReturns401()
            throws Exception {

        mockMvc.perform(
                putAs("invalid", UPDATE_JSON)).andExpect(status().isUnauthorized());

        verifyNoInteractions(commentService);
    }

    // 25. Missing body

    @Test
    void updateWithoutRequestBodyReturns400()
            throws Exception {

        mockMvc.perform(
                putAs("10", "")).andExpect(status().isBadRequest());

        verifyNoInteractions(commentService);
    }

    // 26. Blank body

    @Test
    void updateWithBlankBodyReturns400()
            throws Exception {

        mockMvc.perform(
                putAs("10", """
                        {
                          "body": "   ",
                          "expectedVersion": 1
                        }
                        """)).andExpect(status().isBadRequest());

        verifyNoInteractions(commentService);
    }

    // 27. Missing expected version

    @Test
    void updateWithoutVersionReturns400()
            throws Exception {

        mockMvc.perform(
                putAs("10", """
                        {"body": "Updated text"}
                        """)).andExpect(status().isBadRequest());

        verifyNoInteractions(commentService);
    }

    // 28. Negative version

    @Test
    void updateWithNegativeVersionReturns400()
            throws Exception {

        mockMvc.perform(
                putAs("10", """
                        {
                          "body": "Updated text",
                          "expectedVersion": -1
                        }
                        """)).andExpect(status().isBadRequest());

        verifyNoInteractions(commentService);
    }

    // 29. Non-author edit rejected

    @Test
    void updateAsNonAuthorReturns403()
            throws Exception {

        stubUpdateError(HttpStatus.FORBIDDEN);

        mockMvc.perform(
                putAs("10", UPDATE_JSON)).andExpect(status().isForbidden());
    }

    // 30. Stale edit rejected

    @Test
    void staleUpdateReturns409() throws Exception {

        stubUpdateError(HttpStatus.CONFLICT);

        mockMvc.perform(
                putAs("10", UPDATE_JSON)).andExpect(status().isConflict());
    }

    // 31. Invalid comment ID path

    @Test
    void updateWithInvalidCommentIdReturns400()
            throws Exception {

        mockMvc.perform(
                authenticated(
                        "10",
                        put(BASE + "/invalid")
                                .contentType(
                                        MediaType.APPLICATION_JSON)
                                .content(UPDATE_JSON)))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(commentService);
    }

    // ==========================================
    // DELETE: SOFT DELETE COMMENT
    // ==========================================

    // 32. Successful deletion

    @Test
    void deleteOwnCommentReturns204() throws Exception {

        mockMvc.perform(
                deleteAs("10", "1")).andExpect(status().isNoContent());

        verify(commentService).deleteComment(
                PROJECT_ID,
                DEFECT_ID,
                COMMENT_ID,
                1L,
                ACTOR_ID);
    }

    // 33. Missing JWT

    @Test
    void deleteWithoutJwtReturns401() throws Exception {

        mockMvc.perform(
                delete(COMMENT_URL)
                        .param("expectedVersion", "1"))
                .andExpect(status().isUnauthorized());

        verifyNoInteractions(commentService);
    }

    // 34. Invalid JWT subject

    @Test
    void deleteWithInvalidJwtSubjectReturns401()
            throws Exception {

        mockMvc.perform(
                deleteAs("invalid", "1")).andExpect(status().isUnauthorized());

        verifyNoInteractions(commentService);
    }

    // 35. Missing version parameter

    @Test
    void deleteWithoutVersionReturns400()
            throws Exception {

        mockMvc.perform(
                authenticated(
                        "10",
                        delete(COMMENT_URL)))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(commentService);
    }

    // 36. Non-numeric version

    @Test
    void deleteWithNonNumericVersionReturns400()
            throws Exception {

        mockMvc.perform(
                deleteAs("10", "abc")).andExpect(status().isBadRequest());

        verifyNoInteractions(commentService);
    }

    // 37. Non-author delete rejected

    @Test
    void deleteAsNonAuthorReturns403()
            throws Exception {

        stubDeleteError(HttpStatus.FORBIDDEN, 1L);

        mockMvc.perform(
                deleteAs("10", "1")).andExpect(status().isForbidden());

        verify(commentService).deleteComment(
                PROJECT_ID,
                DEFECT_ID,
                COMMENT_ID,
                1L,
                ACTOR_ID);
    }

    // 38. Stale delete rejected

    @Test
    void staleDeleteReturns409() throws Exception {

        stubDeleteError(HttpStatus.CONFLICT, 1L);

        mockMvc.perform(
                deleteAs("10", "1")).andExpect(status().isConflict());
    }

    // 39. Already-deleted comment

    @Test
    void deletingAlreadyDeletedCommentReturns404()
            throws Exception {

        stubDeleteError(HttpStatus.NOT_FOUND, 1L);

        mockMvc.perform(
                deleteAs("10", "1")).andExpect(status().isNotFound());
    }

    // 40. Negative version reaches service validation

    @Test
    void deleteWithNegativeVersionReturns400()
            throws Exception {

        stubDeleteError(HttpStatus.BAD_REQUEST, -1L);

        mockMvc.perform(
                deleteAs("10", "-1")).andExpect(status().isBadRequest());

        verify(commentService).deleteComment(
                PROJECT_ID,
                DEFECT_ID,
                COMMENT_ID,
                -1L,
                ACTOR_ID);
    }
}
