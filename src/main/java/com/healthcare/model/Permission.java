package com.healthcare.model;

/** One thing a user may do. Each role holds an {@link java.util.EnumSet} of these. */
public enum Permission {
    // patient
    BOOK_APPOINTMENT,
    VIEW_OWN_RECORDS,
    EDIT_OWN_PROFILE,
    GIVE_FEEDBACK,
    // doctor
    MANAGE_OWN_SCHEDULE,
    VIEW_PATIENT_RECORDS,
    WRITE_PATIENT_RECORDS,
    VIEW_OWN_FEEDBACK,
    // admin (note: no clinical permission - admins run the system, they do not read records)
    MANAGE_USERS,
    MANAGE_ALL_APPOINTMENTS,
    VIEW_ANALYTICS,
    CHANGE_SETTINGS,
    ISSUE_RESET_CODES
}
