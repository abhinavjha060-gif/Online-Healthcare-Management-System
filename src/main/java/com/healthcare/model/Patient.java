package com.healthcare.model;

import com.healthcare.PatientDashboard;
import javafx.stage.Stage;

import java.util.Collections;
import java.util.EnumSet;
import java.util.Set;

/** A patient: books appointments and reads / edits only their own data. */
public class Patient extends User {

    private static final Set<Permission> PERMISSIONS = Collections.unmodifiableSet(EnumSet.of(
            Permission.BOOK_APPOINTMENT, Permission.VIEW_OWN_RECORDS,
            Permission.EDIT_OWN_PROFILE, Permission.GIVE_FEEDBACK));

    public Patient(int userId, String fullName, String email) {
        super(userId, fullName, email);
    }

    @Override public String getRole() { return "Patient"; }

    @Override public void openDashboard(Stage stage) { new PatientDashboard().show(stage); }

    @Override public Set<Permission> permissions() { return PERMISSIONS; }
}
