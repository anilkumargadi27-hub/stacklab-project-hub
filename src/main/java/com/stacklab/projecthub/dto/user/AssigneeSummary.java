package com.stacklab.projecthub.dto.user;

import com.stacklab.projecthub.domain.entity.User;
import com.stacklab.projecthub.domain.enums.UserRole;

public record AssigneeSummary(
        Long id,
        String fullName,
        String email,
        UserRole role
) {
    public static AssigneeSummary from(User user) {
        return new AssigneeSummary(
                user.getId(),
                user.getFullName(),
                user.getEmail(),
                user.getRole()
        );
    }
}
