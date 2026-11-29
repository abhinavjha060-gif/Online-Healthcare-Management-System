package com.healthcare.dao;

import com.healthcare.exception.DataAccessException;
import com.healthcare.model.AppointmentRow;

import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/** DAO for the admin's Appointment Management screen. */
public class AdminAppointmentDAO extends BaseDAO implements Repository<AppointmentRow, Integer> {

    private static final String SELECT = "SELECT a.appointment_id, a.doctor_id, up.full_name AS patient_name, "
            + "ud.full_name AS doctor_name, a.appointment_date, a.appointment_time, a.status "
            + "FROM appointments a "
            + "JOIN users up ON up.user_id = a.patient_id "
            + "JOIN users ud ON ud.user_id = a.doctor_id ";

    private final AuditDAO audit = new AuditDAO();

    private static AppointmentRow map(ResultSet rs) throws SQLException {
        return new AppointmentRow(rs.getInt("appointment_id"), rs.getInt("doctor_id"),
                rs.getString("patient_name"), rs.getString("doctor_name"),
                rs.getDate("appointment_date").toLocalDate(), rs.getTime("appointment_time").toLocalTime(),
                rs.getString("status"));
    }

    /** Every appointment, with patient and doctor names (JOIN of 3 tables). */
    @Override
    public List<AppointmentRow> findAll() throws DataAccessException {
        return execute(con -> {
            List<AppointmentRow> list = new ArrayList<>();
            try (PreparedStatement ps = con.prepareStatement(
                    SELECT + "ORDER BY a.appointment_date DESC, a.appointment_time DESC");
                 ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    list.add(map(rs));
                }
            }
            return list;
        });
    }

    @Override
    public Optional<AppointmentRow> findById(Integer appointmentId) throws DataAccessException {
        return execute(con -> {
            try (PreparedStatement ps = con.prepareStatement(SELECT + "WHERE a.appointment_id = ?")) {
                ps.setInt(1, appointmentId);
                try (ResultSet rs = ps.executeQuery()) {
                    return rs.next() ? Optional.of(map(rs)) : Optional.<AppointmentRow>empty();
                }
            }
        });
    }

    public List<AppointmentRow> getAll() throws DataAccessException {
        return findAll();
    }

    /** One patient, as shown in the "Schedule appointment" drop-down. */
    public static class PatientItem {
        public final int id;
        public final String name;

        public PatientItem(int id, String name) {
            this.id = id;
            this.name = name;
        }
    }

    /** All active patients (for the admin's "Schedule Appointment" form). */
    public List<PatientItem> getPatients() throws DataAccessException {
        return execute(con -> {
            List<PatientItem> list = new ArrayList<>();
            try (PreparedStatement ps = con.prepareStatement(
                    "SELECT p.patient_id, u.full_name FROM patients p "
                            + "JOIN users u ON u.user_id = p.patient_id "
                            + "WHERE u.status = 'Active' ORDER BY u.full_name");
                 ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    list.add(new PatientItem(rs.getInt(1), rs.getString(2)));
                }
            }
            return list;
        });
    }

    /**
     * Admin schedules an appointment for a patient with the same rules as the patient's own
     * booking (working hours + the unique slot key).
     *
     * @return null when booked, otherwise a message to show to the admin
     */
    public String schedule(int patientId, int doctorId, LocalDate date, LocalTime time, String reason)
            throws DataAccessException {

        if (date.isBefore(LocalDate.now())) {
            return "You cannot schedule an appointment in the past.";
        }

        AppointmentDAO appointments = new AppointmentDAO();

        String notAvailable = appointments.checkAvailability(doctorId, date, time);
        if (notAvailable != null) {
            return notAvailable;
        }

        String result = appointments.book(patientId, doctorId, date, time, reason);

        if (AppointmentDAO.BOOKED.equals(result)) {
            return null;
        }
        return AppointmentDAO.SLOT_TAKEN.equals(result)
                ? "That slot is already booked. Please choose another time."
                : "Could not schedule the appointment. Please try again.";
    }

    /**
     * Moves a Pending / Confirmed appointment to a new date and time (same doctor). The UPDATE
     * is protected by the same unique key: a clash makes the database answer 1062.
     *
     * @return null when moved, otherwise a message to show to the admin
     */
    public String reschedule(int appointmentId, LocalDate date, LocalTime time) throws DataAccessException {

        if (date.isBefore(LocalDate.now())) {
            return "You cannot move an appointment to a past date.";
        }

        Integer doctorId = execute(con -> {
            try (PreparedStatement ps = con.prepareStatement(
                    "SELECT doctor_id FROM appointments "
                            + "WHERE appointment_id = ? AND status IN ('Pending','Confirmed')")) {
                ps.setInt(1, appointmentId);
                try (ResultSet rs = ps.executeQuery()) {
                    return rs.next() ? rs.getInt(1) : null;
                }
            }
        });
        if (doctorId == null) {
            return "Only Pending or Confirmed appointments can be rescheduled.";
        }

        String notAvailable = new AppointmentDAO().checkAvailability(doctorId, date, time);
        if (notAvailable != null) {
            return notAvailable;
        }

        try {
            execute(con -> {
                try (PreparedStatement ps = con.prepareStatement(
                        "UPDATE appointments SET appointment_date = ?, appointment_time = ? "
                                + "WHERE appointment_id = ?")) {
                    ps.setDate(1, java.sql.Date.valueOf(date));
                    ps.setTime(2, java.sql.Time.valueOf(time));
                    ps.setInt(3, appointmentId);
                    ps.executeUpdate();
                }
                return null;
            });
        } catch (DataAccessException e) {
            if (e.isDuplicateKey()) {
                return "That slot is already booked. Please choose another time.";
            }
            throw e;
        }
        audit.logCurrentQuietly(AuditDAO.APPOINTMENT_STATUS, "appointment", String.valueOf(appointmentId),
                "Rescheduled to " + date + " " + time);
        return null;
    }

    /** Pending -> Confirmed. */
    public boolean confirm(int appointmentId) throws DataAccessException {
        return update("UPDATE appointments SET status = 'Confirmed' "
                + "WHERE appointment_id = ? AND status = 'Pending'", appointmentId, "Confirmed by admin");
    }

    /** Pending/Confirmed -> Cancelled. */
    public boolean cancel(int appointmentId) throws DataAccessException {
        return update("UPDATE appointments SET status = 'Cancelled' "
                + "WHERE appointment_id = ? AND status IN ('Pending', 'Confirmed')",
                appointmentId, "Cancelled by admin");
    }

    /** Removes the appointment row completely. */
    public boolean delete(int appointmentId) throws DataAccessException {
        return update("DELETE FROM appointments WHERE appointment_id = ?", appointmentId, "Deleted by admin");
    }

    private boolean update(String sql, int appointmentId, String what) throws DataAccessException {
        boolean changed = execute(con -> {
            try (PreparedStatement ps = con.prepareStatement(sql)) {
                ps.setInt(1, appointmentId);
                return ps.executeUpdate() == 1;
            }
        });
        if (changed) {
            audit.logCurrentQuietly(AuditDAO.APPOINTMENT_STATUS, "appointment",
                    String.valueOf(appointmentId), what);
        }
        return changed;
    }
}
