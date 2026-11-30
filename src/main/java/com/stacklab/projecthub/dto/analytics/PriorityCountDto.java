package com.stacklab.projecthub.dto.analytics;

import com.stacklab.projecthub.domain.enums.TaskPriority;

public record PriorityCountDto(
        TaskPriority priority,
        long count
) {
}
