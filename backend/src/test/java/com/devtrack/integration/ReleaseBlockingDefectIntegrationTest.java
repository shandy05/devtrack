
package com.devtrack.integration;

import com.devtrack.dto.release.ReleaseBlockingDefectResponse;
import com.devtrack.dto.release.ReleaseReadinessResponse;

import com.devtrack.enums.DefectStatus;

import com.devtrack.service.ReleaseBlockingDefectService;
import com.devtrack.service.ReleaseReadinessService;

import org.junit.jupiter.api.Test;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import org.springframework.data.domain.Page;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
class ReleaseBlockingDefectIntegrationTest {

    private static final Long PROJECT_ID = 1L;
    private static final Long MANAGER_ID = 2L;
    private static final Long DEVELOPER_ID = 1L;

    @Autowired
    private ReleaseBlockingDefectService blockerService;

    @Autowired
    private ReleaseReadinessService readinessService;

    // ==========================================
    // HELPER
    // ==========================================

    private Page<ReleaseBlockingDefectResponse> read(
            Long releaseId,
            int page,
            int size,
            Long userId) {

        return blockerService.getBlockingDefects(
                PROJECT_ID,
                releaseId,
                page,
                size,
                userId);
    }

    // ==========================================
    // TEST 1 — RELEASE #1 HAS ONE BLOCKER
    // ==========================================

    @Test
    void releaseOneReturnsExistingBlockingDefect() {

        Page<ReleaseBlockingDefectResponse> result = read(1L, 0, 10, MANAGER_ID);

        assertEquals(1L, result.getTotalElements());

        ReleaseBlockingDefectResponse blocker = result.getContent().get(0);

        assertEquals(312L, blocker.defectId());

        assertEquals(
                DefectStatus.IN_PROGRESS,
                blocker.status());

        assertNotNull(blocker.title());
        assertFalse(blocker.title().isBlank());

        assertNotNull(blocker.linkedAt());
    }

    // ==========================================
    // TEST 2 — RELEASE #2 HAS NO BLOCKERS
    // ==========================================

    @Test
    void releasedVersionHasNoBlockingDefects() {

        Page<ReleaseBlockingDefectResponse> result = read(2L, 0, 10, MANAGER_ID);

        assertTrue(result.isEmpty());
        assertEquals(0L, result.getTotalElements());
    }

    // ==========================================
    // TEST 3 — RELEASE #3 HAS NO BLOCKERS
    // ==========================================

    @Test
    void cancelledVersionHasNoBlockingDefects() {

        Page<ReleaseBlockingDefectResponse> result = read(3L, 0, 10, MANAGER_ID);

        assertTrue(result.isEmpty());
        assertEquals(0L, result.getTotalElements());
    }

    // ==========================================
    // TEST 4 — PAGINATION
    // ==========================================

    @Test
    void secondPageIsEmptyForSingleBlocker() {

        Page<ReleaseBlockingDefectResponse> result = read(1L, 1, 1, MANAGER_ID);

        assertTrue(result.isEmpty());
        assertEquals(1L, result.getTotalElements());
    }

    // ==========================================
    // TEST 5 — SUMMARY AND DETAILS AGREE
    // ==========================================

    @Test
    void blockerCountMatchesReadinessSummary() {

        ReleaseReadinessResponse summary = readinessService.getReleaseReadiness(
                PROJECT_ID,
                1L,
                MANAGER_ID);

        Page<ReleaseBlockingDefectResponse> details = read(1L, 0, 10, MANAGER_ID);

        assertEquals(
                summary.blockingDefects(),
                details.getTotalElements());

        assertEquals(
                1L,
                summary.blockingDefects());
    }

    // ==========================================
    // TEST 6 — DEVELOPER READ ACCESS
    // ==========================================

    @Test
    void developerCanReadBlockingDefects() {

        Page<ReleaseBlockingDefectResponse> result = read(1L, 0, 10, DEVELOPER_ID);

        assertEquals(1L, result.getTotalElements());

        assertEquals(
                312L,
                result.getContent().get(0).defectId());
    }
}
