package com.healthcare.exception;

public class AccessDeniedException extends HealthcareException {
    public AccessDeniedException(String message) {
        super(message);
    }
}
