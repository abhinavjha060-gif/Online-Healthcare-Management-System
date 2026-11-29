package com.healthcare.dao;

import com.healthcare.dao.ClinicalAccess.Mode;
import com.healthcare.exception.AccessDeniedException;
import com.healthcare.exception.DataAccessException;
import com.healthcare.model.Permission;
import com.healthcare.model.User;
import com.healthcare.security.FieldCipher;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * DAO for the `medical_records` table.
 * <ul>
 *   <li>Every method takes the ACTING user and checks {@link ClinicalAccess} first
 *       (patient: own data, doctor: patients with a non-cancelled appointment, admin: nothing).</li>
 *   <li>diagnosis, prescription and notes are encrypted here (with PatientHealthDAO, the only
 *       classes that call {@link FieldCipher}).</li>
 *   <li>Reads and writes are written to audit_log (ids only, never the content).</li>
 * </ul>
 */
public class MedicalRecordDAO extends BaseDAO {

    private static final DateTimeFormatter DATE_FORMAT =
            DateTimeFormatter.ofPattern("dd/MM/yyyy", Locale.ENGLISH);

    private final FieldCipher cipher;
    private final AuditDAO audit = new AuditDAO();

    public MedicalRecordDAO() {
        this(null);
    }

    /** @param cipher null = the application-wide cipher (tests may pass their own) */
    public MedicalRecordDAO(FieldCipher cipher) {
        this.cipher = cipher;
    }

    private FieldCipher cipher() {
        return cipher != null ? cipher : FieldCipher.shared();
    }

    /** One medical record. */
    public static class RecordItem {
        public final String date;
        public final String doctorName;
        public final String diagnosis;
        public final String prescription;
        public final String notes;

        public RecordItem(String date, String doctorName, String diagnosis,
                          String prescription, String notes) {
            this.date = date;
            this.doctorName = doctorName;
            this.diagnosis = diagnosis;
            this.prescription = prescription == null ? "" : prescription;
            this.notes = notes == null ? "" : notes;
        }
    }

    /** One row of the doctor's patient list. */
    public static class PatientSummary {
        public final int patientId;
        public final String name;
        public final String age;
        public final String lastDiagnosis;

        public PatientSummary(int patientId, String name, String age, String lastDiagnosis) {
            this.patientId = patientId;
            this.name = name;
            this.age = age;
            this.lastDiagnosis = lastDiagnosis;
        }
    }

    /** One record of a doctor, with its id so it can be edited. */
    public static class EditableRecord {
        public final int recordId;
        public final String date;
        public final String diagnosis;
        public final String prescription;
        public final String notes;

        public EditableRecord(int recordId, String date, String diagnosis, String prescription, String notes) {
            this.recordId = recordId;
            this.date = date;
            this.diagnosis = diagnosis == null ? "" : diagnosis;
            this.prescription = prescription == null ? "" : prescription;
            this.notes = notes == null ? "" : notes;
        }

        @Override
        public String toString() {
            return date + " - " + diagnosis;
        }
    }

    // ------------------------------------------------------------------
    // reads
    // ------------------------------------------------------------------

    /** Records this doctor wrote for this patient (newest first), for editing. */
    public List<EditableRecord> getEditableRecords(User actor, int patientId)
            throws DataAccessException, AccessDeniedException {

        ClinicalAccess.require(this, actor, patientId, Mode.READ, "medical_records");

        String sql = "SELECT record_id, record_date, diagnosis, prescription, notes "
                + "FROM medical_records WHERE patient_id = ? AND doctor_id = ? "
                + "ORDER BY record_date DESC, record_id DESC";

        List<EditableRecord> list = execute(con -> {
            List<EditableRecord> rows = new ArrayList<>();
            try (PreparedStatement ps = con.prepareStatement(sql)) {
                ps.setInt(1, patientId);
                ps.setInt(2, actor.getUserId());
                try (ResultSet rs = ps.executeQuery()) {
                    while (rs.next()) {
                        rows.add(new EditableRecord(rs.getInt("record_id"),
                                rs.getDate("record_date").toLocalDate().format(DATE_FORMAT),
                                rs.getString("diagnosis"), rs.getString("prescription"), rs.getString("notes")));
                    }
                }
            }
            return rows;
        });
        List<EditableRecord> plain = new ArrayList<>();
        for (EditableRecord r : list) {
            plain.add(new EditableRecord(r.recordId, r.date, cipher().decrypt(r.diagnosis),
                    cipher().decrypt(r.prescription), cipher().decrypt(r.notes)));
        }
        audit.log(actor, AuditDAO.RECORD_READ, "patient", String.valueOf(patientId),
                plain.size() + " record(s) opened for editing", true);
        return plain;
    }

    /** Medical history of one patient (JOIN with users to get the doctor's name). */
    public List<RecordItem> getForPatient(User actor, int patientId)
            throws DataAccessException, AccessDeniedException {

        ClinicalAccess.require(this, actor, patientId, Mode.READ, "medical_records");

        String sql = "SELECT m.record_date, u.full_name, m.diagnosis, m.prescription, m.notes "
                + "FROM medical_records m JOIN users u ON u.user_id = m.doctor_id "
                + "WHERE m.patient_id = ? ORDER BY m.record_date DESC, m.record_id DESC";

        List<RecordItem> list = queryRecords(sql, patientId, -1);
        audit.log(actor, AuditDAO.RECORD_READ, "patient", String.valueOf(patientId),
                list.size() + " record(s) read", true);
        return list;
    }

    /** Records one doctor has written for one patient (the acting doctor). */
    public List<RecordItem> getForDoctorAndPatient(User actor, int patientId)
            throws DataAccessException, AccessDeniedException {

        ClinicalAccess.require(this, actor, patientId, Mode.READ, "medical_records");

        String sql = "SELECT m.record_date, u.full_name, m.diagnosis, m.prescription, m.notes "
                + "FROM medical_records m JOIN users u ON u.user_id = m.doctor_id "
                + "WHERE m.patient_id = ? AND m.doctor_id = ? "
                + "ORDER BY m.record_date DESC, m.record_id DESC";

        List<RecordItem> list = queryRecords(sql, patientId, actor.getUserId());
        audit.log(actor, AuditDAO.RECORD_READ, "patient", String.valueOf(patientId),
                list.size() + " record(s) read", true);
        return list;
    }

    /**
     * Visits with the diagnosis the doctor wrote, for the patient's profile screen.
     * Each row = {date dd/MM/yyyy, doctor, reason, diagnosis, prescription}.
     */
    public List<String[]> getConsultations(User actor, int patientId)
            throws DataAccessException, AccessDeniedException {

        ClinicalAccess.require(this, actor, patientId, Mode.READ, "medical_records");

        String sql = "SELECT m.record_date, u.full_name, a.reason, m.diagnosis, m.prescription "
                + "FROM medical_records m JOIN users u ON u.user_id = m.doctor_id "
                + "LEFT JOIN appointments a ON a.appointment_id = m.appointment_id "
                + "WHERE m.patient_id = ? ORDER BY m.record_date DESC, m.record_id DESC";

        List<String[]> raw = execute(con -> {
            List<String[]> rows = new ArrayList<>();
            try (PreparedStatement ps = con.prepareStatement(sql)) {
                ps.setInt(1, patientId);
                try (ResultSet rs = ps.executeQuery()) {
                    while (rs.next()) {
                        rows.add(new String[]{rs.getDate("record_date").toLocalDate().format(DATE_FORMAT),
                                rs.getString("full_name"), rs.getString("reason"),
                                rs.getString("diagnosis"), rs.getString("prescription")});
                    }
                }
            }
            return rows;
        });
        List<String[]> rows = new ArrayList<>();
        for (String[] r : raw) {
            rows.add(new String[]{r[0], r[1], nz(r[2]), nz(cipher().decrypt(r[3])), nz(cipher().decrypt(r[4]))});
        }
        audit.log(actor, AuditDAO.RECORD_READ, "patient", String.valueOf(patientId),
                rows.size() + " consultation(s) read", true);
        return rows;
    }

    /**
     * Patients who have a NON-CANCELLED appointment with the acting doctor, with age and the
     * doctor's latest diagnosis for them.
     */
    public List<PatientSummary> getPatientsOfDoctor(User actor) throws DataAccessException, AccessDeniedException {

        if (actor == null || !actor.can(Permission.VIEW_PATIENT_RECORDS)) {
            audit.logQuietly(actor, AuditDAO.ACCESS_DENIED, "medical_records", "patient list",
                    "patient list requested without permission", false);
            throw new AccessDeniedException("Only doctors can list their patients.");
        }

        String sql = "SELECT p.patient_id, u.full_name, "
                + "TIMESTAMPDIFF(YEAR, p.date_of_birth, CURDATE()) AS age, "
                + "(SELECT m.diagnosis FROM medical_records m "
                + "  WHERE m.patient_id = p.patient_id AND m.doctor_id = ? "
                + "  ORDER BY m.record_date DESC, m.record_id DESC LIMIT 1) AS last_diagnosis "
                + "FROM patients p JOIN users u ON u.user_id = p.patient_id "
                + "WHERE EXISTS (SELECT 1 FROM appointments a WHERE a.doctor_id = ? "
                + "              AND a.patient_id = p.patient_id AND a.status <> 'Cancelled') "
                + "ORDER BY u.full_name";

        List<Object[]> raw = execute(con -> {
            List<Object[]> rows = new ArrayList<>();
            try (PreparedStatement ps = con.prepareStatement(sql)) {
                ps.setInt(1, actor.getUserId());
                ps.setInt(2, actor.getUserId());
                try (ResultSet rs = ps.executeQuery()) {
                    while (rs.next()) {
                        int age = rs.getInt("age");
                        boolean noAge = rs.wasNull();
                        rows.add(new Object[]{rs.getInt("patient_id"), rs.getString("full_name"),
                                noAge ? "-" : String.valueOf(age), rs.getString("last_diagnosis")});
                    }
                }
            }
            return rows;
        });

        List<PatientSummary> list = new ArrayList<>();
        for (Object[] r : raw) {
            String dx = cipher().decrypt((String) r[3]);
            list.add(new PatientSummary((Integer) r[0], (String) r[1], (String) r[2],
                    dx == null || dx.isEmpty() ? "-" : dx));
        }
        audit.log(actor, AuditDAO.RECORD_READ, "patient list", String.valueOf(actor.getUserId()),
                list.size() + " patient(s) listed", true);
        return list;
    }

    private List<RecordItem> queryRecords(String sql, int patientId, int doctorId) throws DataAccessException {
        List<RecordItem> raw = execute(con -> {
            List<RecordItem> rows = new ArrayList<>();
            try (PreparedStatement ps = con.prepareStatement(sql)) {
                ps.setInt(1, patientId);
                if (doctorId >= 0) {
                    ps.setInt(2, doctorId);
                }
                try (ResultSet rs = ps.executeQuery()) {
                    while (rs.next()) {
                        rows.add(new RecordItem(rs.getDate("record_date").toLocalDate().format(DATE_FORMAT),
                                rs.getString("full_name"), rs.getString("diagnosis"),
                                rs.getString("prescription"), rs.getString("notes")));
                    }
                }
            }
            return rows;
        });
        List<RecordItem> list = new ArrayList<>();
        for (RecordItem r : raw) {
            list.add(new RecordItem(r.date, r.doctorName, cipher().decrypt(r.diagnosis),
                    cipher().decrypt(r.prescription), cipher().decrypt(r.notes)));
        }
        return list;
    }

    // ------------------------------------------------------------------
    // writes
    // ------------------------------------------------------------------

    /** Doctor writes a new record for one of his patients. */
    public void addRecord(User actor, int patientId, String diagnosis, String prescription, String notes)
            throws DataAccessException, AccessDeniedException {

        ClinicalAccess.require(this, actor, patientId, Mode.WRITE_RECORD, "medical_records");

        execute(con -> {
            try {
                insertRecord(con, patientId, actor.getUserId(), null, diagnosis, prescription, notes, LocalDate.now());
            } catch (DataAccessException e) {
                throw new SQLException(e.getMessage(), e);
            }
            return null;
        });
        audit.log(actor, AuditDAO.RECORD_WRITE, "patient", String.valueOf(patientId), "record created", true);
    }

    /** Doctor updates one of his own records. */
    public boolean updateRecord(User actor, int recordId, String diagnosis, String prescription, String notes)
            throws DataAccessException, AccessDeniedException {

        Integer patientId = execute(con -> {
            try (PreparedStatement ps = con.prepareStatement(
                    "SELECT patient_id FROM medical_records WHERE record_id = ? AND doctor_id = ?")) {
                ps.setInt(1, recordId);
                ps.setInt(2, actor == null ? -1 : actor.getUserId());
                try (ResultSet rs = ps.executeQuery()) {
                    return rs.next() ? rs.getInt(1) : null;
                }
            }
        });
        if (patientId == null) {
            audit.logQuietly(actor, AuditDAO.ACCESS_DENIED, "medical_records", String.valueOf(recordId),
                    "record not owned by this user", false);
            throw new AccessDeniedException("You can only change records you wrote yourself.");
        }
        ClinicalAccess.require(this, actor, patientId, Mode.WRITE_RECORD, "medical_records");

        boolean changed = execute(con -> {
            try (PreparedStatement ps = con.prepareStatement(
                    "UPDATE medical_records SET diagnosis = ?, prescription = ?, notes = ? "
                            + "WHERE record_id = ? AND doctor_id = ?")) {
                ps.setString(1, cipher().encrypt(diagnosis));
                ps.setString(2, cipher().encrypt(prescription));
                ps.setString(3, cipher().encrypt(notes));
                ps.setInt(4, recordId);
                ps.setInt(5, actor.getUserId());
                return ps.executeUpdate() == 1;
            }
        });
        if (changed) {
            audit.log(actor, AuditDAO.RECORD_WRITE, "patient", String.valueOf(patientId),
                    "record " + recordId + " updated", true);
        }
        return changed;
    }

    /**
     * Low-level insert (no access check, no audit): used by DatabaseInitializer and inside the
     * transaction of DoctorAppointmentDAO.complete, which have already decided who may write.
     */
    public void insertRecord(Connection con, int patientId, int doctorId, Integer appointmentId,
                             String diagnosis, String prescription, String notes, LocalDate date)
            throws DataAccessException {

        String sql = "INSERT INTO medical_records "
                + "(patient_id, doctor_id, appointment_id, diagnosis, prescription, notes, record_date) "
                + "VALUES (?, ?, ?, ?, ?, ?, ?)";
        try (PreparedStatement ps = con.prepareStatement(sql)) {
            ps.setInt(1, patientId);
            ps.setInt(2, doctorId);
            if (appointmentId == null) {
                ps.setNull(3, java.sql.Types.INTEGER);
            } else {
                ps.setInt(3, appointmentId);
            }
            ps.setString(4, cipher().encrypt(diagnosis));
            ps.setString(5, cipher().encrypt(prescription));
            ps.setString(6, cipher().encrypt(notes));
            ps.setDate(7, java.sql.Date.valueOf(date));
            ps.executeUpdate();
        } catch (SQLException e) {
            throw new DataAccessException("Database error: " + e.getMessage(), e);
        }
    }

    private static String nz(String s) {
        return s == null || s.isEmpty() ? "-" : s;
    }
}
