package com.healthcare.exception;

/** The acting user is not allowed to see or change that data. Every occurrence is written to audit_log. */
public class AccessDeniedException extends HealthcareException {

    public AccessDeniedException(String message) {
        super(message);
    }
}
