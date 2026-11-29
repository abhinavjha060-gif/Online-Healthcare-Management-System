package com.healthcare.model;

import javafx.stage.Stage;

import java.util.Set;

/**
 * A person who logged in. Abstract: the three roles are {@link Patient}, {@link Doctor}
 * and {@link Admin}. Each role decides for itself
 * (runtime polymorphism) which dashboard it opens and what it is allowed to do, so no code
 * needs a role if-chain: <code>user.openDashboard(stage)</code>, <code>user.can(Permission.X)</code>.
 */
public abstract class User {

    private final int userId;
    private final String fullName;
    private final String email;

    /** Set by AuthService after login when the account still uses a temporary password. */
    private volatile boolean mustChangePassword;

    protected User(int userId, String fullName, String email) {
        this.userId = userId;
        this.fullName = fullName;
        this.email = email;
    }

    public int getUserId()      { return userId; }
    public String getFullName() { return fullName; }
    public String getEmail()    { return email; }

    public boolean isMustChangePassword()           { return mustChangePassword; }
    public void setMustChangePassword(boolean flag) { this.mustChangePassword = flag; }

    /** "Patient", "Doctor" or "Admin" - the value stored in users.role. */
    public abstract String getRole();

    /** Shows this role's home screen. */
    public abstract void openDashboard(Stage stage);

    /** What this role may do (unmodifiable). */
    public abstract Set<Permission> permissions();

    public final boolean can(Permission permission) {
        return permissions().contains(permission);
    }

    @Override
    public String toString() {
        return getRole() + "#" + userId;
    }
}
