package com.stacklab.projecthub.dto.analytics;

import com.stacklab.projecthub.domain.enums.UserRole;

public record EmployeePerformanceDto(
        Long employeeId,
        String fullName,
        String email,
        UserRole role,
        boolean active,
        long assignedCount,
        long completedCount,
        long pendingCount,
        long overdueCount,
        double completionPercentage
) {
}
