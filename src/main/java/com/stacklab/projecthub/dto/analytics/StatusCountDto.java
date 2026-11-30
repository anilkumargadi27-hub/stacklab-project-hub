package com.stacklab.projecthub.dto.analytics;

import com.stacklab.projecthub.domain.enums.TaskStatus;

public record StatusCountDto(
        TaskStatus status,
        long count
) {
}
