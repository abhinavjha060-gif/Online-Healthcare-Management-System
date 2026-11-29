package com.healthcare.exception;

/** The doctor is not working at that time, or the slot was taken by someone else. */
public class SlotUnavailableException extends HealthcareException {

    public SlotUnavailableException(String message) {
        super(message);
    }
}
