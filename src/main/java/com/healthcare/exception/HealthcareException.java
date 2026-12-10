package com.healthcare.exception;

public class HealthcareException extends Exception {
    public HealthcareException(String message) {
        super(message);
    }

    public HealthcareException(String message, Throwable cause) {
        super(message, cause);
    }
}
