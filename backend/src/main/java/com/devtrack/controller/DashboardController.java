
package com.devtrack.controller;

import com.devtrack.dto.dashboard.DashboardStatsResponse;
import com.devtrack.service.DashboardService;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/dashboard")
public class DashboardController {

    private final DashboardService dashboardService;

    public DashboardController(
            DashboardService dashboardService) {

        this.dashboardService = dashboardService;
    }

    // ==========================================
    // AUTHENTICATED DASHBOARD STATISTICS
    // GET /api/dashboard/stats
    // ==========================================

    @GetMapping("/stats")
    public ResponseEntity<DashboardStatsResponse> getStats(
            @AuthenticationPrincipal Jwt jwt) {

        if (jwt == null || jwt.getSubject() == null) {
            throw new ResponseStatusException(
                    HttpStatus.UNAUTHORIZED,
                    "Authentication required");
        }

        Long userId;

        try {
            userId = Long.valueOf(jwt.getSubject());

            if (userId <= 0) {
                throw new NumberFormatException(
                        "Invalid user ID");
            }

        } catch (NumberFormatException exception) {
            throw new ResponseStatusException(
                    HttpStatus.UNAUTHORIZED,
                    "Invalid authentication token");
        }

        DashboardStatsResponse response = dashboardService.getStats(userId);

        return ResponseEntity.ok(response);
    }
}
