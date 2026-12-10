package com.healthcare.dao;

import com.healthcare.exception.DataAccessException;
import com.healthcare.model.PatientAppointment;

import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

public class DoctorAppointmentDAO extends BaseDAO {
    private final AuditDAO audit = new AuditDAO();

    //returns all appointments of a doctor
    public List<PatientAppointment> getForDoctor(int doctorId) throws DataAccessException {
        String sql = "SELECT a.appointment_id, a.patient_id, u.full_name, "
                + "a.appointment_date, a.appointment_time, a.reason, a.status "
                + "FROM appointments a JOIN users u ON u.user_id = a.patient_id "
                + "WHERE a.doctor_id = ? ORDER BY a.appointment_date, a.appointment_time";

        return execute(con -> {
            List<PatientAppointment> list = new ArrayList<>();
            try (PreparedStatement ps = con.prepareStatement(sql)) {
                ps.setInt(1, doctorId);
                try (ResultSet rs = ps.executeQuery()) {
                    while (rs.next()) {
                        list.add(new PatientAppointment(
                                rs.getInt("appointment_id"), rs.getInt("patient_id"), rs.getString("full_name"),
                                rs.getDate("appointment_date").toLocalDate(),
                                rs.getTime("appointment_time").toLocalTime(),
                                rs.getString("reason"), rs.getString("status")));
                    }
                }
            }
            return list;
        });
    }

    //confirms a pending appointment
    public boolean confirm(int appointmentId, int doctorId) throws DataAccessException {
        return changeStatus(appointmentId, doctorId, "Confirmed", "'Pending'");
    }

    //cancels an appointment
    public boolean cancel(int appointmentId, int doctorId) throws DataAccessException {
        return changeStatus(appointmentId, doctorId, "Cancelled", "'Pending','Confirmed'");
    }

    //changes the status when the current status allows it
    private boolean changeStatus(int appointmentId, int doctorId, String newStatus, String allowedFrom)
            throws DataAccessException {
        String sql = "UPDATE appointments SET status = ? WHERE appointment_id = ? AND doctor_id = ? "
                + "AND status IN (" + allowedFrom + ")";
        boolean changed = execute(con -> {
            try (PreparedStatement ps = con.prepareStatement(sql)) {
                ps.setString(1, newStatus);
                ps.setInt(2, appointmentId);
                ps.setInt(3, doctorId);
                return ps.executeUpdate() == 1;
            }
        });
        if (changed) {
            audit.log(doctorId, null, AuditDAO.APPOINTMENT_STATUS, "appointment",
                    String.valueOf(appointmentId), newStatus + " by doctor", true);
        }
        return changed;
    }

    //completes the visit and saves the diagnosis and prescription
    public boolean complete(int appointmentId, int doctorId, int patientId,
                            String diagnosis, String prescription) throws DataAccessException {
        boolean done = inTransaction(con -> {
            int changed;
            try (PreparedStatement ps = con.prepareStatement(
                    "UPDATE appointments SET status = 'Completed' "
                            + "WHERE appointment_id = ? AND doctor_id = ? AND patient_id = ? "
                            + "AND status = 'Confirmed'")) {
                ps.setInt(1, appointmentId);
                ps.setInt(2, doctorId);
                ps.setInt(3, patientId);
                changed = ps.executeUpdate();
            }
            if (changed != 1) {
                return false;
            }
            try {
                new MedicalRecordDAO().insertRecord(con, patientId, doctorId, appointmentId,
                        diagnosis, prescription, null, LocalDate.now());
            } catch (DataAccessException e) {
                throw new java.sql.SQLException(e.getMessage(), e);
            }
            return true;
        });

        if (done) {
            audit.log(doctorId, null, AuditDAO.APPOINTMENT_STATUS, "appointment",
                    String.valueOf(appointmentId), "Completed by doctor", true);
            audit.log(doctorId, null, AuditDAO.RECORD_WRITE, "patient", String.valueOf(patientId),
                    "record created when completing appointment " + appointmentId, true);
        }
        return done;
    }
}
