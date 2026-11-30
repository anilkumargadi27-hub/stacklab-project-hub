package com.stacklab.projecthub.dto.project;

import com.stacklab.projecthub.domain.entity.Project;

import java.time.Instant;

public record ProjectResponse(
        Long id,
        String name,
        String description,
        Long managerId,
        String managerName,
        String managerEmail,
        boolean archived,
        Instant createdAt,
        Instant updatedAt
) {
    public static ProjectResponse from(Project project) {
        return new ProjectResponse(
                project.getId(),
                project.getName(),
                project.getDescription(),
                project.getManager().getId(),
                project.getManager().getFullName(),
                project.getManager().getEmail(),
                project.isArchived(),
                project.getCreatedAt(),
                project.getUpdatedAt()
        );
    }
}
