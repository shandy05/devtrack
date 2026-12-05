
package com.devtrack.controller;

import com.devtrack.dto.release.ChangeReleaseStatusRequest;
import com.devtrack.dto.release.CreateProjectReleaseRequest;
import com.devtrack.dto.release.LinkDefectToReleaseRequest;
import com.devtrack.dto.release.ProjectReleaseResponse;
import com.devtrack.dto.release.ReleaseDefectResponse;
import com.devtrack.dto.release.UpdateProjectReleaseRequest;

import com.devtrack.enums.ReleaseStatus;

import com.devtrack.service.ProjectReleaseService;
import com.devtrack.service.ReleaseDefectService;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;

import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;

import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.security.web.method.annotation.AuthenticationPrincipalArgumentResolver;

import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import org.springframework.validation.beanvalidation.LocalValidatorFactoryBean;
import org.springframework.web.server.ResponseStatusException;

import java.time.OffsetDateTime;
import java.util.List;

import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@ExtendWith(MockitoExtension.class)
class ReleaseControllersMvcTest {

    private static final String RELEASES = "/api/projects/1/releases";

    private static final String RELEASE_DETAIL = RELEASES + "/1";

    private static final String RELEASE_STATUS = RELEASE_DETAIL + "/status";

    private static final String RELEASE_DEFECTS = RELEASE_DETAIL + "/defects";

    private static final String CREATE_JSON = """
            {
              "name": "DevTrack Version 2.0",
              "versionLabel": "2.0.0",
              "description": "New release",
              "plannedReleaseAt": "2027-02-10T10:00:00Z"
            }
            """;

    private static final String UPDATE_JSON = """
            {
              "name": "Release Candidate",
              "versionLabel": "1.0.0",
              "description": "Quality assurance",
              "plannedReleaseAt": "2027-02-10T10:00:00Z",
              "expectedVersion": 1
            }
            """;

    private static final String STATUS_JSON = """
            {
              "status": "PLANNED",
              "expectedVersion": 1,
              "plannedReleaseAt": "2027-02-10T10:00:00Z"
            }
            """;

    private static final String LINK_JSON = """
            {
              "defectId": 312
            }
            """;

    @Mock
    private ProjectReleaseService releaseService;

    @Mock
    private ReleaseDefectService releaseDefectService;

    private MockMvc mockMvc;

    private LocalValidatorFactoryBean validator;

    // ==========================================
    // MVC TEST SETUP
    // ==========================================

    @BeforeEach
    void setUp() {

        validator = new LocalValidatorFactoryBean();
        validator.afterPropertiesSet();

        mockMvc = MockMvcBuilders
                .standaloneSetup(
                        new ProjectReleaseController(
                                releaseService),
                        new ReleaseDefectController(
                                releaseDefectService))
                .setCustomArgumentResolvers(
                        new AuthenticationPrincipalArgumentResolver())
                .setValidator(validator)
                .build();

        authenticateAs("2");
    }

    @AfterEach
    void tearDown() {

        SecurityContextHolder.clearContext();

        validator.close();
    }

    // ==========================================
    // SIMULATED AUTHENTICATED JWT
    // ==========================================

    private void authenticateAs(String subject) {

        Jwt jwt = Jwt.withTokenValue("mvc-test-token")
                .header("alg", "none")
                .subject(subject)
                .build();

        SecurityContextHolder
                .getContext()
                .setAuthentication(
                        new JwtAuthenticationToken(jwt));
    }

    // ==========================================
    // TEST RESPONSE FIXTURES
    // ==========================================

    private ProjectReleaseResponse releaseResponse() {

        OffsetDateTime timestamp = OffsetDateTime.parse(
                "2026-12-02T15:31:55Z");

        return new ProjectReleaseResponse(
                1L,
                1L,
                "DevTrack Version 1.0",
                "1.0.0",
                "Initial release",
                ReleaseStatus.DRAFT,
                OffsetDateTime.parse(
                        "2027-01-20T10:00:00Z"),
                null,
                2L,
                "DevTrack Project Manager",
                timestamp,
                timestamp,
                1L);
    }

    private ReleaseDefectResponse defectResponse() {

        return new ReleaseDefectResponse(
                2L,
                1L,
                312L,
                2L,
                "DevTrack Project Manager",
                OffsetDateTime.parse(
                        "2026-12-03T20:11:55Z"));
    }

    // ==========================================
    // GROUP 1 — PROJECT RELEASE CONTROLLER
    // ==========================================

    @Test
    void createReleaseReturns201() throws Exception {

        when(releaseService.createRelease(
                eq(1L),
                any(CreateProjectReleaseRequest.class),
                eq(2L))).thenReturn(releaseResponse());

        mockMvc.perform(
                post(RELEASES)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(CREATE_JSON))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(1))
                .andExpect(jsonPath("$.projectId").value(1))
                .andExpect(
                        jsonPath("$.versionLabel")
                                .value("1.0.0"))
                .andExpect(
                        jsonPath("$.status")
                                .value("DRAFT"));

        verify(releaseService).createRelease(
                eq(1L),
                any(CreateProjectReleaseRequest.class),
                eq(2L));
    }

    @Test
    void listReleasesReturns200() throws Exception {

        Page<ProjectReleaseResponse> page = new PageImpl<>(
                List.of(releaseResponse()),
                PageRequest.of(0, 10),
                1);

        when(releaseService.getProjectReleases(
                1L, 0, 10, 2L)).thenReturn(page);

        mockMvc.perform(
                get(RELEASES)
                        .param("page", "0")
                        .param("size", "10"))
                .andExpect(status().isOk())
                .andExpect(
                        jsonPath("$.totalElements")
                                .value(1))
                .andExpect(
                        jsonPath("$.content[0].id")
                                .value(1));
    }

    @Test
    void getReleaseByIdReturns200() throws Exception {

        when(releaseService.getReleaseById(
                1L, 1L, 2L)).thenReturn(releaseResponse());

        mockMvc.perform(
                get(RELEASE_DETAIL))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(1))
                .andExpect(
                        jsonPath("$.version")
                                .value(1));
    }

    @Test
    void updateReleaseReturns200() throws Exception {

        when(releaseService.updateRelease(
                eq(1L),
                eq(1L),
                any(UpdateProjectReleaseRequest.class),
                eq(2L))).thenReturn(releaseResponse());

        mockMvc.perform(
                put(RELEASE_DETAIL)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(UPDATE_JSON))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(1));
    }

    @Test
    void changeReleaseStatusReturns200() throws Exception {

        when(releaseService.changeReleaseStatus(
                eq(1L),
                eq(1L),
                any(ChangeReleaseStatusRequest.class),
                eq(2L))).thenReturn(releaseResponse());

        mockMvc.perform(
                patch(RELEASE_STATUS)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(STATUS_JSON))
                .andExpect(status().isOk());

        verify(releaseService).changeReleaseStatus(
                eq(1L),
                eq(1L),
                argThat(request -> request.status() == ReleaseStatus.PLANNED
                        && request.expectedVersion() == 1L),
                eq(2L));
    }

    @Test
    void missingJwtRejectsReleaseCreation()
            throws Exception {

        SecurityContextHolder.clearContext();

        mockMvc.perform(
                post(RELEASES)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(CREATE_JSON))
                .andExpect(status().isUnauthorized());

        verifyNoInteractions(releaseService);
    }

    @Test
    void missingJwtRejectsReleaseListing()
            throws Exception {

        SecurityContextHolder.clearContext();

        mockMvc.perform(get(RELEASES))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void invalidJwtSubjectReturns401()
            throws Exception {

        authenticateAs("not-a-user-id");

        mockMvc.perform(
                get(RELEASE_DETAIL))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void blankReleaseNameReturns400()
            throws Exception {

        mockMvc.perform(
                post(RELEASES)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "name": "   ",
                                  "versionLabel": "2.0.0"
                                }
                                """))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(releaseService);
    }

    @Test
    void missingVersionLabelReturns400()
            throws Exception {

        mockMvc.perform(
                post(RELEASES)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "name": "Release Without Version"
                                }
                                """))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(releaseService);
    }

    @Test
    void updateWithoutExpectedVersionReturns400()
            throws Exception {

        mockMvc.perform(
                put(RELEASE_DETAIL)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "name": "Candidate",
                                  "versionLabel": "1.0.0"
                                }
                                """))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(releaseService);
    }

    @Test
    void statusChangeWithoutExpectedVersionReturns400()
            throws Exception {

        mockMvc.perform(
                patch(RELEASE_STATUS)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "status": "PLANNED"
                                }
                                """))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(releaseService);
    }

    @Test
    void statusChangeWithoutStatusReturns400()
            throws Exception {

        mockMvc.perform(
                patch(RELEASE_STATUS)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "expectedVersion": 1
                                }
                                """))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(releaseService);
    }

    @Test
    void releasePermissionFailureReturns403()
            throws Exception {

        when(releaseService.createRelease(
                eq(1L),
                any(CreateProjectReleaseRequest.class),
                eq(2L))).thenThrow(
                        new ResponseStatusException(
                                HttpStatus.FORBIDDEN,
                                "Insufficient permissions"));

        mockMvc.perform(
                post(RELEASES)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(CREATE_JSON))
                .andExpect(status().isForbidden());
    }

    @Test
    void duplicateReleaseReturns409()
            throws Exception {

        when(releaseService.createRelease(
                eq(1L),
                any(CreateProjectReleaseRequest.class),
                eq(2L))).thenThrow(
                        new ResponseStatusException(
                                HttpStatus.CONFLICT,
                                "Duplicate release version"));

        mockMvc.perform(
                post(RELEASES)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(CREATE_JSON))
                .andExpect(status().isConflict());
    }

    @Test
    void missingReleaseReturns404()
            throws Exception {

        when(releaseService.getReleaseById(
                1L, 1L, 2L)).thenThrow(
                        new ResponseStatusException(
                                HttpStatus.NOT_FOUND,
                                "Release not found"));

        mockMvc.perform(
                get(RELEASE_DETAIL))
                .andExpect(status().isNotFound());
    }

    @Test
    void invalidReleasePaginationReturns400()
            throws Exception {

        when(releaseService.getProjectReleases(
                1L, -1, 10, 2L)).thenThrow(
                        new ResponseStatusException(
                                HttpStatus.BAD_REQUEST,
                                "Invalid page"));

        mockMvc.perform(
                get(RELEASES)
                        .param("page", "-1"))
                .andExpect(status().isBadRequest());
    }

    // ==========================================
    // GROUP 2 — RELEASE DEFECT CONTROLLER
    // ==========================================

    @Test
    void linkDefectReturns201() throws Exception {

        when(releaseDefectService.linkDefect(
                eq(1L),
                eq(1L),
                any(LinkDefectToReleaseRequest.class),
                eq(2L))).thenReturn(defectResponse());

        mockMvc.perform(
                post(RELEASE_DEFECTS)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(LINK_JSON))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(2))
                .andExpect(
                        jsonPath("$.releaseId").value(1))
                .andExpect(
                        jsonPath("$.defectId").value(312));
    }

    @Test
    void listLinkedDefectsReturns200()
            throws Exception {

        Page<ReleaseDefectResponse> page = new PageImpl<>(
                List.of(defectResponse()),
                PageRequest.of(0, 10),
                1);

        when(releaseDefectService.getReleaseDefects(
                1L, 1L, 0, 10, 2L)).thenReturn(page);

        mockMvc.perform(
                get(RELEASE_DEFECTS)
                        .param("page", "0")
                        .param("size", "10"))
                .andExpect(status().isOk())
                .andExpect(
                        jsonPath("$.totalElements")
                                .value(1))
                .andExpect(
                        jsonPath("$.content[0].defectId")
                                .value(312));
    }

    @Test
    void unlinkDefectReturns204()
            throws Exception {

        mockMvc.perform(
                delete(RELEASE_DEFECTS + "/312"))
                .andExpect(status().isNoContent());

        verify(releaseDefectService).unlinkDefect(
                1L,
                1L,
                312L,
                2L);
    }

    @Test
    void missingJwtRejectsLinking()
            throws Exception {

        SecurityContextHolder.clearContext();

        mockMvc.perform(
                post(RELEASE_DEFECTS)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(LINK_JSON))
                .andExpect(status().isUnauthorized());

        verifyNoInteractions(releaseDefectService);
    }

    @Test
    void missingJwtRejectsListing()
            throws Exception {

        SecurityContextHolder.clearContext();

        mockMvc.perform(
                get(RELEASE_DEFECTS))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void missingJwtRejectsUnlinking()
            throws Exception {

        SecurityContextHolder.clearContext();

        mockMvc.perform(
                delete(RELEASE_DEFECTS + "/312"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void invalidJwtSubjectRejectsLinking()
            throws Exception {

        authenticateAs("invalid");

        mockMvc.perform(
                post(RELEASE_DEFECTS)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(LINK_JSON))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void missingDefectIdReturns400()
            throws Exception {

        mockMvc.perform(
                post(RELEASE_DEFECTS)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(releaseDefectService);
    }

    @Test
    void zeroDefectIdReturns400()
            throws Exception {

        mockMvc.perform(
                post(RELEASE_DEFECTS)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "defectId": 0
                                }
                                """))
                .andExpect(status().isBadRequest());
    }

    @Test
    void negativeDefectIdReturns400()
            throws Exception {

        mockMvc.perform(
                post(RELEASE_DEFECTS)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "defectId": -5
                                }
                                """))
                .andExpect(status().isBadRequest());
    }

    @Test
    void duplicateDefectLinkReturns409()
            throws Exception {

        when(releaseDefectService.linkDefect(
                eq(1L),
                eq(1L),
                any(LinkDefectToReleaseRequest.class),
                eq(2L))).thenThrow(
                        new ResponseStatusException(
                                HttpStatus.CONFLICT,
                                "Defect already linked"));

        mockMvc.perform(
                post(RELEASE_DEFECTS)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(LINK_JSON))
                .andExpect(status().isConflict());
    }

    @Test
    void developerLinkFailureReturns403()
            throws Exception {

        when(releaseDefectService.linkDefect(
                eq(1L),
                eq(1L),
                any(LinkDefectToReleaseRequest.class),
                eq(2L))).thenThrow(
                        new ResponseStatusException(
                                HttpStatus.FORBIDDEN,
                                "Not a release manager"));

        mockMvc.perform(
                post(RELEASE_DEFECTS)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(LINK_JSON))
                .andExpect(status().isForbidden());
    }

    @Test
    void developerUnlinkFailureReturns403()
            throws Exception {

        doThrow(
                new ResponseStatusException(
                        HttpStatus.FORBIDDEN,
                        "Not a release manager"))
                .when(releaseDefectService).unlinkDefect(
                        1L, 1L, 312L, 2L);

        mockMvc.perform(
                delete(RELEASE_DEFECTS + "/312"))
                .andExpect(status().isForbidden());
    }

    @Test
    void terminalReleaseLinkFailureReturns409()
            throws Exception {

        when(releaseDefectService.linkDefect(
                eq(1L),
                eq(1L),
                any(LinkDefectToReleaseRequest.class),
                eq(2L))).thenThrow(
                        new ResponseStatusException(
                                HttpStatus.CONFLICT,
                                "Release is terminal"));

        mockMvc.perform(
                post(RELEASE_DEFECTS)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(LINK_JSON))
                .andExpect(status().isConflict());
    }

    @Test
    void nonexistentDefectReturns404()
            throws Exception {

        when(releaseDefectService.linkDefect(
                eq(1L),
                eq(1L),
                any(LinkDefectToReleaseRequest.class),
                eq(2L))).thenThrow(
                        new ResponseStatusException(
                                HttpStatus.NOT_FOUND,
                                "Defect not found"));

        mockMvc.perform(
                post(RELEASE_DEFECTS)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(LINK_JSON))
                .andExpect(status().isNotFound());
    }

    @Test
    void emptyLinkedDefectListReturns200()
            throws Exception {

        when(releaseDefectService.getReleaseDefects(
                1L, 1L, 0, 10, 2L)).thenReturn(
                        Page.empty(PageRequest.of(0, 10)));

        mockMvc.perform(
                get(RELEASE_DEFECTS))
                .andExpect(status().isOk())
                .andExpect(
                        jsonPath("$.totalElements")
                                .value(0))
                .andExpect(
                        jsonPath("$.content").isEmpty());
    }

    @Test
    void invalidLinkedDefectPageSizeReturns400()
            throws Exception {

        when(releaseDefectService.getReleaseDefects(
                1L, 1L, 0, 101, 2L)).thenThrow(
                        new ResponseStatusException(
                                HttpStatus.BAD_REQUEST,
                                "Page size too large"));

        mockMvc.perform(
                get(RELEASE_DEFECTS)
                        .param("size", "101"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void missingDefectAssociationReturns404()
            throws Exception {

        doThrow(
                new ResponseStatusException(
                        HttpStatus.NOT_FOUND,
                        "Association not found"))
                .when(releaseDefectService).unlinkDefect(
                        1L, 1L, 312L, 2L);

        mockMvc.perform(
                delete(RELEASE_DEFECTS + "/312"))
                .andExpect(status().isNotFound());
    }

    @Test
    void missingReleaseDefectListReturns404()
            throws Exception {

        when(releaseDefectService.getReleaseDefects(
                1L, 1L, 0, 10, 2L)).thenThrow(
                        new ResponseStatusException(
                                HttpStatus.NOT_FOUND,
                                "Release not found"));

        mockMvc.perform(
                get(RELEASE_DEFECTS))
                .andExpect(status().isNotFound());
    }
}
