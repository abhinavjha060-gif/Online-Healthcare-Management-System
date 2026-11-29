package com.healthcare.exception;

/**
 * Login, password change or password reset failed.
 * The message is deliberately generic ("Invalid email, password or role.") so the
 * screen never reveals whether an account exists or is locked.
 */
public class AuthenticationException extends HealthcareException {

    public AuthenticationException(String message) {
        super(message);
    }
}
