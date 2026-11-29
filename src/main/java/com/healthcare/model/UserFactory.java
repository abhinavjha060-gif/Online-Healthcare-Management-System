package com.healthcare.model;

/** Builds the right {@link User} subclass from a database row. */
public final class UserFactory {

    private UserFactory() { }

    /** @throws IllegalArgumentException for a role the application does not know */
    public static User fromRow(int userId, String fullName, String email, String role) {
        return switch (role) {
            case "Patient" -> new Patient(userId, fullName, email);
            case "Doctor"  -> new Doctor(userId, fullName, email);
            case "Admin"   -> new Admin(userId, fullName, email);
            default -> throw new IllegalArgumentException("Unknown role: " + role);
        };
    }
}
