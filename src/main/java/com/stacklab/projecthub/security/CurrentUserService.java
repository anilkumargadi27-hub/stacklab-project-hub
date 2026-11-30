package com.stacklab.projecthub.security;

import com.stacklab.projecthub.domain.entity.User;
import com.stacklab.projecthub.exception.ApiException;
import com.stacklab.projecthub.repository.UserRepository;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;

@Service
public class CurrentUserService {

    private final UserRepository userRepository;

    public CurrentUserService(UserRepository userRepository) {
        this.userRepository = userRepository;
    }

    public UserPrincipal requirePrincipal() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || !(authentication.getPrincipal() instanceof UserPrincipal principal)) {
            throw ApiException.unauthorized("AUTH_REQUIRED", "Authentication is required");
        }
        return principal;
    }

    public User requireActiveUser() {
        UserPrincipal principal = requirePrincipal();
        User user = userRepository.findById(principal.getId())
                .orElseThrow(() -> ApiException.unauthorized("AUTH_REQUIRED", "Authenticated user not found"));
        if (!user.isActive()) {
            throw ApiException.unauthorized("ACCOUNT_DEACTIVATED", "This account has been deactivated");
        }
        return user;
    }
}
