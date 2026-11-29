package com.healthcare.exception;

/**
 * Base class of every checked, application-specific failure.
 * Callers can catch this one type to handle anything the business layer throws,
 * or catch a subclass to react to one particular situation.
 */
public class HealthcareException extends Exception {

    public HealthcareException(String message) {
        super(message);
    }

    public HealthcareException(String message, Throwable cause) {
        super(message, cause);
    }
}
