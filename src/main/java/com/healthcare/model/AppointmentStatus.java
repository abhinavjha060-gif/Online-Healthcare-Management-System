package com.healthcare.model;

/** The four states of an appointment (the same words as the `status` ENUM in the database). */
public enum AppointmentStatus {
    PENDING("Pending"),
    CONFIRMED("Confirmed"),
    COMPLETED("Completed"),
    CANCELLED("Cancelled");

    private final String label;

    AppointmentStatus(String label) {
        this.label = label;
    }

    /** Text stored in the database and shown on screen. */
    public String label() {
        return label;
    }

    /** @return the status for a database value, or null when unknown */
    public static AppointmentStatus fromLabel(String text) {
        for (AppointmentStatus s : values()) {
            if (s.label.equalsIgnoreCase(text)) {
                return s;
            }
        }
        return null;
    }
}
