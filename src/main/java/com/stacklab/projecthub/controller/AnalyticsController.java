package com.stacklab.projecthub.controller;

import com.stacklab.projecthub.domain.entity.User;
import com.stacklab.projecthub.dto.analytics.AnalyticsOverviewResponse;
import com.stacklab.projecthub.dto.analytics.AnalyticsSummaryResponse;
import com.stacklab.projecthub.dto.analytics.EmployeePerformanceDto;
import com.stacklab.projecthub.security.CurrentUserService;
import com.stacklab.projecthub.service.AnalyticsService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/analytics")
@Tag(name = "Analytics", description = "Database-aggregated project, task, overdue, and employee completion reports")
public class AnalyticsController {

    private final AnalyticsService analyticsService;
    private final CurrentUserService currentUserService;

    public AnalyticsController(
            AnalyticsService analyticsService,
            CurrentUserService currentUserService) {
        this.analyticsService = analyticsService;
        this.currentUserService = currentUserService;
    }

    @GetMapping("/overview")
    @Operation(summary = "Get combined summary, status/priority breakdowns, and employee completion metrics (Admin or Manager)")
    public ResponseEntity<AnalyticsOverviewResponse> getOverview() {
        User caller = currentUserService.requireActiveUser();
        return ResponseEntity.ok(analyticsService.getOverview(caller));
    }

    @GetMapping("/summary")
    @Operation(summary = "Get project, task, pending, overdue, status, and priority totals (Admin or Manager)")
    public ResponseEntity<AnalyticsSummaryResponse> getSummary() {
        User caller = currentUserService.requireActiveUser();
        return ResponseEntity.ok(analyticsService.getSummary(caller));
    }

    @GetMapping("/employees")
    @Operation(summary = "Get per-employee task counts and completion percentages (Admin or Manager)")
    public ResponseEntity<List<EmployeePerformanceDto>> getEmployees() {
        User caller = currentUserService.requireActiveUser();
        return ResponseEntity.ok(analyticsService.getEmployeePerformance(caller));
    }
}
