package com.stacklab.projecthub.dto.auth;

import com.stacklab.projecthub.dto.user.UserResponse;

public record AuthResponse(
        String accessToken,
        String tokenType,
        long expiresInSeconds,
        UserResponse user
) {
}
