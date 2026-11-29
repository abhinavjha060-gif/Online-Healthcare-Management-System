package com.healthcare.dao;

import com.healthcare.exception.DataAccessException;
import com.healthcare.model.AppointmentRecord;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.format.TextStyle;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/** DAO for appointments (the patient's side). */
public class AppointmentDAO extends BaseDAO {

    public static final String BOOKED = "BOOKED";
    public static final String SLOT_TAKEN = "SLOT ALREADY BOOKED";

    private final DoctorDAO doctors = new DoctorDAO();

    /**
     * Checks the doctor's weekly schedule (`doctor_schedules`).
     *
     * @return null if the doctor works at that day/time, otherwise a message telling the patient when
     */
    public String checkAvailability(int doctorId, LocalDate date, LocalTime time) throws DataAccessException {

        if (!doctors.isAvailable(doctorId)) {
            return "This doctor is currently not accepting appointments.";
        }

        String day = date.getDayOfWeek().getDisplayName(TextStyle.FULL, Locale.ENGLISH);

        String checkSql = "SELECT COUNT(*) FROM doctor_schedules "
                + "WHERE doctor_id = ? AND day_of_week = ? AND ? >= start_time AND ? < end_time";
        String listSql = "SELECT day_of_week, start_time, end_time FROM doctor_schedules "
                + "WHERE doctor_id = ? "
                + "ORDER BY FIELD(day_of_week, 'Monday','Tuesday','Wednesday',"
                + "'Thursday','Friday','Saturday','Sunday'), start_time";

        return execute(con -> {
            try (PreparedStatement ps = con.prepareStatement(checkSql)) {
                ps.setInt(1, doctorId);
                ps.setString(2, day);
                ps.setTime(3, java.sql.Time.valueOf(time));
                ps.setTime(4, java.sql.Time.valueOf(time));
                try (ResultSet rs = ps.executeQuery()) {
                    rs.next();
                    if (rs.getInt(1) > 0) {
                        return null;          // doctor is available
                    }
                }
            }

            StringBuilder msg = new StringBuilder("The doctor is not available on " + day + " at that time.");
            try (PreparedStatement ps = con.prepareStatement(listSql)) {
                ps.setInt(1, doctorId);
                try (ResultSet rs = ps.executeQuery()) {
                    boolean first = true;
                    while (rs.next()) {
                        msg.append(first ? "\n\nAvailable: " : ", ");
                        first = false;
                        msg.append(rs.getString("day_of_week")).append(" ")
                                .append(rs.getString("start_time"), 0, 5).append("-")
                                .append(rs.getString("end_time"), 0, 5);
                    }
                }
            }
            return msg.toString();
        });
    }

    /**
     * Free time slots of a doctor on one date: the weekly working hours cut into pieces of
     * {@code slotMinutes}, minus every slot that is not Cancelled (the same rule as the
     * unique key) and, for today, minus the times that already passed.
     */
    public List<LocalTime> getAvailableSlots(int doctorId, LocalDate date, int slotMinutes)
            throws DataAccessException {

        List<LocalTime> slots = new ArrayList<>();

        if (!doctors.isAvailable(doctorId)) {
            return slots;
        }

        String day = date.getDayOfWeek().getDisplayName(TextStyle.FULL, Locale.ENGLISH);
        String blocksSql = "SELECT start_time, end_time FROM doctor_schedules "
                + "WHERE doctor_id = ? AND day_of_week = ? ORDER BY start_time";
        String bookedSql = "SELECT appointment_time FROM appointments "
                + "WHERE doctor_id = ? AND appointment_date = ? AND status <> 'Cancelled'";

        Set<LocalTime> booked = new HashSet<>();

        execute(con -> {
            try (PreparedStatement ps = con.prepareStatement(bookedSql)) {
                ps.setInt(1, doctorId);
                ps.setDate(2, java.sql.Date.valueOf(date));
                try (ResultSet rs = ps.executeQuery()) {
                    while (rs.next()) {
                        booked.add(rs.getTime(1).toLocalTime());
                    }
                }
            }
            try (PreparedStatement ps = con.prepareStatement(blocksSql)) {
                ps.setInt(1, doctorId);
                ps.setString(2, day);
                try (ResultSet rs = ps.executeQuery()) {
                    while (rs.next()) {
                        LocalTime start = rs.getTime(1).toLocalTime();
                        LocalTime end = rs.getTime(2).toLocalTime();
                        for (LocalTime t = start; !t.plusMinutes(slotMinutes).isAfter(end);
                             t = t.plusMinutes(slotMinutes)) {
                            slots.add(t);
                            if (t.plusMinutes(slotMinutes).isBefore(t)) {
                                break;      // passed midnight
                            }
                        }
                    }
                }
            }
            return null;
        });

        boolean today = date.equals(LocalDate.now());
        LocalTime now = LocalTime.now();
        slots.removeIf(t -> booked.contains(t) || (today && !t.isAfter(now)));
        return slots;
    }

    public LocalDate findNextAvailableDate(int doctorId, LocalDate from, int slotMinutes)
            throws DataAccessException {

        for (int i = 0; i < 60; i++) {
            LocalDate day = from.plusDays(i);
            if (!getAvailableSlots(doctorId, day, slotMinutes).isEmpty()) {
                return day;
            }
        }
        return null;
    }

    /**
     * Books an appointment with a plain INSERT. No lock and no stored procedure: the UNIQUE key
     * uq_doctor_slot (doctor, date, time, active_slot) lets the database itself refuse the
     * second of two simultaneous bookings with error 1062.
     *
     * @return "BOOKED" or "SLOT ALREADY BOOKED"
     */
    public String book(int patientId, int doctorId, LocalDate date, LocalTime time, String reason)
            throws DataAccessException {

        String sql = "INSERT INTO appointments "
                + "(patient_id, doctor_id, appointment_date, appointment_time, reason, status) "
                + "VALUES (?, ?, ?, ?, ?, 'Pending')";
        try {
            String result = execute(con -> {
                try (PreparedStatement ps = con.prepareStatement(sql)) {
                    ps.setInt(1, patientId);
                    ps.setInt(2, doctorId);
                    ps.setDate(3, java.sql.Date.valueOf(date));
                    ps.setTime(4, java.sql.Time.valueOf(time));
                    ps.setString(5, reason);
                    ps.executeUpdate();
                }
                return BOOKED;
            });
            new AuditDAO().logCurrentQuietly(AuditDAO.APPOINTMENT_STATUS, "appointment",
                    "new", "Booked (Pending): patient " + patientId + " with doctor " + doctorId);
            return result;
        } catch (DataAccessException e) {
            if (e.isDuplicateKey()) {
                return SLOT_TAKEN;
            }
            throw e;
        }
    }

    /** All appointments of one patient, newest first (JOIN to get the doctor's name). */
    public List<AppointmentRecord> getPatientAppointments(int patientId) throws DataAccessException {

        String sql = "SELECT a.appointment_id, u.full_name, d.specialization, "
                + "a.appointment_date, a.appointment_time, a.status, a.reason, "
                + "(f.feedback_id IS NOT NULL) AS rated "
                + "FROM appointments a "
                + "JOIN doctors d ON d.doctor_id = a.doctor_id "
                + "JOIN users u   ON u.user_id   = d.doctor_id "
                + "LEFT JOIN feedback f ON f.appointment_id = a.appointment_id "
                + "WHERE a.patient_id = ? "
                + "ORDER BY a.appointment_date DESC, a.appointment_time DESC";

        return execute(con -> {
            List<AppointmentRecord> list = new ArrayList<>();
            try (PreparedStatement ps = con.prepareStatement(sql)) {
                ps.setInt(1, patientId);
                try (ResultSet rs = ps.executeQuery()) {
                    while (rs.next()) {
                        list.add(new AppointmentRecord(
                                rs.getInt("appointment_id"),
                                rs.getString("full_name"),
                                rs.getString("specialization"),
                                rs.getDate("appointment_date").toLocalDate(),
                                rs.getTime("appointment_time").toLocalTime(),
                                rs.getString("status"),
                                rs.getString("reason"),
                                rs.getBoolean("rated")));
                    }
                }
            }
            return list;
        });
    }

    /** Cancels the patient's own Pending / Confirmed appointment. @return true if one row changed */
    public boolean cancel(int appointmentId, int patientId) throws DataAccessException {
        boolean changed = execute(con -> {
            try (PreparedStatement ps = con.prepareStatement(
                    "UPDATE appointments SET status = 'Cancelled' "
                            + "WHERE appointment_id = ? AND patient_id = ? AND status IN ('Pending', 'Confirmed')")) {
                ps.setInt(1, appointmentId);
                ps.setInt(2, patientId);
                return ps.executeUpdate() == 1;
            }
        });
        if (changed) {
            new AuditDAO().logCurrentQuietly(AuditDAO.APPOINTMENT_STATUS, "appointment",
                    String.valueOf(appointmentId), "Cancelled by patient " + patientId);
        }
        return changed;
    }

}
