package com.healthcare.dao;

import com.healthcare.exception.AccessDeniedException;
import com.healthcare.exception.DataAccessException;
import com.healthcare.model.Permission;
import com.healthcare.model.User;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;

final class ClinicalAccess {
    enum Mode {
        READ,
        WRITE_RECORD,
        WRITE_HEALTH,
        WRITE_PROFILE
    }

    private ClinicalAccess() { }

    //throws and logs the denial if the user may not access the patient's data
    static void require(BaseDAO dao, User actor, int patientId, Mode mode, String what)
            throws AccessDeniedException, DataAccessException {
        String reason = denialReason(dao, actor, patientId, mode);
        if (reason == null) {
            return;
        }
        new AuditDAO().logQuietly(actor, AuditDAO.ACCESS_DENIED, what, String.valueOf(patientId),
                mode + ": " + reason, false);
        throw new AccessDeniedException("You are not allowed to access this patient's data.");
    }

    //returns why access is denied, or null if it is allowed
    private static String denialReason(BaseDAO dao, User actor, int patientId, Mode mode)
            throws DataAccessException {
        if (actor == null) {
            return "no logged-in user";
        }

        boolean own = actor.getUserId() == patientId;

        switch (mode) {
            case READ:
                if (own && actor.can(Permission.VIEW_OWN_RECORDS)) {
                    return null;
                }
                if (actor.can(Permission.VIEW_PATIENT_RECORDS) && hasAppointment(dao, actor, patientId)) {
                    return null;
                }
                break;

            case WRITE_RECORD:
                if (actor.can(Permission.WRITE_PATIENT_RECORDS) && hasAppointment(dao, actor, patientId)) {
                    return null;
                }
                break;

            case WRITE_HEALTH:
                if (own && actor.can(Permission.EDIT_OWN_PROFILE)) {
                    return null;
                }
                if (actor.can(Permission.WRITE_PATIENT_RECORDS) && hasAppointment(dao, actor, patientId)) {
                    return null;
                }
                break;

            case WRITE_PROFILE:
                if (own && actor.can(Permission.EDIT_OWN_PROFILE)) {
                    return null;
                }
                break;
        }
        return actor.getRole() + " " + actor.getUserId() + " has no right to patient " + patientId;
    }

    //checks if the doctor has a non-cancelled appointment with the patient
    private static boolean hasAppointment(BaseDAO dao, User doctor, int patientId) throws DataAccessException {
        try (Connection con = dao.open();
             PreparedStatement ps = con.prepareStatement(
                     "SELECT 1 FROM appointments WHERE doctor_id = ? AND patient_id = ? "
                             + "AND status <> 'Cancelled' LIMIT 1")) {
            ps.setInt(1, doctor.getUserId());
            ps.setInt(2, patientId);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next();
            }
        } catch (SQLException e) {
            throw new DataAccessException("Database error: " + e.getMessage(), e);
        }
    }
}
