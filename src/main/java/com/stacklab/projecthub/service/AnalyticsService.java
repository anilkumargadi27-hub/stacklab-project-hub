package com.stacklab.projecthub.service;

import com.stacklab.projecthub.domain.entity.User;
import com.stacklab.projecthub.domain.enums.TaskPriority;
import com.stacklab.projecthub.domain.enums.TaskStatus;
import com.stacklab.projecthub.domain.enums.UserRole;
import com.stacklab.projecthub.dto.analytics.*;
import com.stacklab.projecthub.exception.ApiException;
import com.stacklab.projecthub.repository.AnalyticsRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.util.Arrays;
import java.util.List;
import java.util.Map;

@Service
public class AnalyticsService {

    private final AnalyticsRepository analyticsRepository;
    private final Clock clock;

    public AnalyticsService(AnalyticsRepository analyticsRepository, Clock clock) {
        this.analyticsRepository = analyticsRepository;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public AnalyticsOverviewResponse getOverview(User caller) {
        Long managerScope = resolveManagerScope(caller);
        Instant now = clock.instant();
        AnalyticsRepository.ProjectTotals projectTotals = analyticsRepository.fetchProjectTotals(managerScope);
        AnalyticsRepository.TaskTotals taskTotals = analyticsRepository.fetchTaskTotals(managerScope, now);
        List<StatusCountDto> statusCounts = mapStatusCounts(analyticsRepository.fetchCountsByStatus(managerScope));
        List<PriorityCountDto> priorityCounts = mapPriorityCounts(analyticsRepository.fetchCountsByPriority(managerScope));
        List<EmployeePerformanceDto> employees = analyticsRepository.fetchEmployeePerformance(managerScope, now);

        return new AnalyticsOverviewResponse(
                managerScope == null ? "ORGANIZATION" : "MANAGER_OWNED_PROJECTS",
                now,
                projectTotals.totalProjects(),
                projectTotals.activeProjects(),
                projectTotals.archivedProjects(),
                taskTotals.totalTasks(),
                taskTotals.completedTasks(),
                taskTotals.pendingTasks(),
                taskTotals.overdueTasks(),
                statusCounts,
                priorityCounts,
                employees
        );
    }

    @Transactional(readOnly = true)
    public AnalyticsSummaryResponse getSummary(User caller) {
        Long managerScope = resolveManagerScope(caller);
        Instant now = clock.instant();
        AnalyticsRepository.ProjectTotals projectTotals = analyticsRepository.fetchProjectTotals(managerScope);
        AnalyticsRepository.TaskTotals taskTotals = analyticsRepository.fetchTaskTotals(managerScope, now);
        List<StatusCountDto> statusCounts = mapStatusCounts(analyticsRepository.fetchCountsByStatus(managerScope));
        List<PriorityCountDto> priorityCounts = mapPriorityCounts(analyticsRepository.fetchCountsByPriority(managerScope));

        return new AnalyticsSummaryResponse(
                managerScope == null ? "ORGANIZATION" : "MANAGER_OWNED_PROJECTS",
                now,
                projectTotals.totalProjects(),
                projectTotals.activeProjects(),
                projectTotals.archivedProjects(),
                taskTotals.totalTasks(),
                taskTotals.completedTasks(),
                taskTotals.pendingTasks(),
                taskTotals.overdueTasks(),
                statusCounts,
                priorityCounts
        );
    }

    @Transactional(readOnly = true)
    public List<EmployeePerformanceDto> getEmployeePerformance(User caller) {
        Long managerScope = resolveManagerScope(caller);
        return analyticsRepository.fetchEmployeePerformance(managerScope, clock.instant());
    }

    private Long resolveManagerScope(User caller) {
        if (caller.getRole() == UserRole.ADMIN) {
            return null;
        }
        if (caller.getRole() == UserRole.MANAGER) {
            return caller.getId();
        }
        throw ApiException.forbidden("ACCESS_DENIED",
                "Analytics reports are restricted to Administrators and Managers");
    }

    private List<StatusCountDto> mapStatusCounts(Map<TaskStatus, Long> counts) {
        return Arrays.stream(TaskStatus.values())
                .map(s -> new StatusCountDto(s, counts.getOrDefault(s, 0L)))
                .toList();
    }

    private List<PriorityCountDto> mapPriorityCounts(Map<TaskPriority, Long> counts) {
        return Arrays.stream(TaskPriority.values())
                .map(p -> new PriorityCountDto(p, counts.getOrDefault(p, 0L)))
                .toList();
    }
}
