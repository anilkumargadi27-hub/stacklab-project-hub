package com.stacklab.projecthub.exception;

import org.springframework.http.HttpStatus;

public class OptimisticConflictException extends ApiException {

    private final Long currentVersion;

    public OptimisticConflictException(String message, Long currentVersion) {
        super(HttpStatus.CONFLICT, "OPTIMISTIC_LOCK_CONFLICT", message);
        this.currentVersion = currentVersion;
    }

    public Long getCurrentVersion() {
        return currentVersion;
    }
}
