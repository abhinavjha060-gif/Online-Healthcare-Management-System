package com.healthcare.model;

import javafx.stage.Stage;

import java.util.Set;

public abstract class User {
    private final int userId;
    private final String fullName;
    private final String email;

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

    public abstract String getRole();

    //opens the dashboard of this user type
    public abstract void openDashboard(Stage stage);

    //returns what this user type may do
    public abstract Set<Permission> permissions();

    //checks if the user has the permission
    public final boolean can(Permission permission) {
        return permissions().contains(permission);
    }

    @Override
    public String toString() {
        return getRole() + "#" + userId;
    }
}
