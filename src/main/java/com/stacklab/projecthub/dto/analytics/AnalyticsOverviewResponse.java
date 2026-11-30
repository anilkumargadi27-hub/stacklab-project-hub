package com.stacklab.projecthub.dto.analytics;

import java.time.Instant;
import java.util.List;

public record AnalyticsOverviewResponse(
        String scope,
        Instant generatedAt,
        long totalProjects,
        long activeProjects,
        long archivedProjects,
        long totalTasks,
        long completedTasks,
        long pendingTasks,
        long overdueTasks,
        List<StatusCountDto> tasksByStatus,
        List<PriorityCountDto> tasksByPriority,
        List<EmployeePerformanceDto> employeePerformance
) {
}
