package com.healthcare.model;

import com.healthcare.AdminDashboard;
import javafx.stage.Stage;

import java.util.Collections;
import java.util.EnumSet;
import java.util.Set;

/** An administrator: manages users, appointments and settings, but has NO clinical permission. */
public class Admin extends User {

    private static final Set<Permission> PERMISSIONS = Collections.unmodifiableSet(EnumSet.of(
            Permission.MANAGE_USERS, Permission.MANAGE_ALL_APPOINTMENTS, Permission.VIEW_ANALYTICS,
            Permission.CHANGE_SETTINGS, Permission.ISSUE_RESET_CODES));

    public Admin(int userId, String fullName, String email) {
        super(userId, fullName, email);
    }

    @Override public String getRole() { return "Admin"; }

    @Override public void openDashboard(Stage stage) { new AdminDashboard().show(stage); }

    @Override public Set<Permission> permissions() { return PERMISSIONS; }
}
