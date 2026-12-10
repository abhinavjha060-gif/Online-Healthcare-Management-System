package com.healthcare.model;

public enum AppointmentStatus {
    PENDING("Pending"),
    CONFIRMED("Confirmed"),
    COMPLETED("Completed"),
    CANCELLED("Cancelled");

    private final String label;

    AppointmentStatus(String label) {
        this.label = label;
    }

    //returns the text shown for the status
    public String label() {
        return label;
    }

    //finds the status for a text
    public static AppointmentStatus fromLabel(String text) {
        for (AppointmentStatus s : values()) {
            if (s.label.equalsIgnoreCase(text)) {
                return s;
            }
        }
        return null;
    }
}
