package com.healthcare.model;

import com.healthcare.DoctorDashboard;
import javafx.stage.Stage;

import java.util.Collections;
import java.util.EnumSet;
import java.util.Set;

/** A doctor: manages their own schedule and reads / writes records of their own patients. */
public class Doctor extends User {

    private static final Set<Permission> PERMISSIONS = Collections.unmodifiableSet(EnumSet.of(
            Permission.MANAGE_OWN_SCHEDULE, Permission.VIEW_PATIENT_RECORDS,
            Permission.WRITE_PATIENT_RECORDS, Permission.VIEW_OWN_FEEDBACK));

    public Doctor(int userId, String fullName, String email) {
        super(userId, fullName, email);
    }

    @Override public String getRole() { return "Doctor"; }

    @Override public void openDashboard(Stage stage) { new DoctorDashboard().show(stage); }

    @Override public Set<Permission> permissions() { return PERMISSIONS; }
}
