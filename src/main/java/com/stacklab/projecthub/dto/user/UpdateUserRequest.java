package com.stacklab.projecthub.dto.user;

import com.stacklab.projecthub.domain.enums.UserRole;
import jakarta.validation.constraints.Size;

public record UpdateUserRequest(
        @Size(min = 2, max = 120, message = "Full name must be between 2 and 120 characters")
        String fullName,

        UserRole role,

        Boolean active,

        @Size(min = 8, max = 72, message = "Password must be between 8 and 72 characters")
        String password
) {
}
