package com.healthcare.model;

public final class UserFactory {
    private UserFactory() { }

    //creates the right user object for a role
    public static User fromRow(int userId, String fullName, String email, String role) {
        return switch (role) {
            case "Patient" -> new Patient(userId, fullName, email);
            case "Doctor"  -> new Doctor(userId, fullName, email);
            case "Admin"   -> new Admin(userId, fullName, email);
            default -> throw new IllegalArgumentException("Unknown role: " + role);
        };
    }
}
