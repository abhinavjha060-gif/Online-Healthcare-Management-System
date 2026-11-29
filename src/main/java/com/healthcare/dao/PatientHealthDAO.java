package com.healthcare.dao;

import com.healthcare.dao.ClinicalAccess.Mode;
import com.healthcare.exception.AccessDeniedException;
import com.healthcare.exception.DataAccessException;
import com.healthcare.model.User;
import com.healthcare.security.FieldCipher;

import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.util.HashMap;
import java.util.Map;

/**
 * DAO for the patient's health notes (conditions, allergies, medicines ...) stored as key/value
 * rows in `patient_health_info`. The values are encrypted here; access is checked per acting user
 * (the patient themself, or a doctor who has a non-cancelled appointment with them; never an admin).
 */
public class PatientHealthDAO extends BaseDAO {

    public static final String CONDITIONS         = "conditions";
    public static final String PREVIOUS_DISEASES  = "previous_diseases";
    public static final String SURGERIES          = "surgeries";
    public static final String FAMILY_HISTORY     = "family_history";
    public static final String MEDICINE_ALLERGIES = "medicine_allergies";
    public static final String FOOD_ALLERGIES     = "food_allergies";
    public static final String OTHER_ALLERGIES    = "other_allergies";
    public static final String MEDICATIONS        = "medications";
    public static final String VACCINATIONS       = "vaccinations";
    public static final String TEST_RESULTS       = "test_results";
    public static final String MEDICAL_NOTES      = "medical_notes";

    // emergency contact (the PATIENT edits these two; the phone number is in `patients`)
    public static final String EMERGENCY_NAME         = "emergency_name";
    public static final String EMERGENCY_RELATIONSHIP = "emergency_relationship";

    private final FieldCipher cipher;
    private final AuditDAO audit = new AuditDAO();

    public PatientHealthDAO() {
        this(null);
    }

    public PatientHealthDAO(FieldCipher cipher) {
        this.cipher = cipher;
    }

    private FieldCipher cipher() {
        return cipher != null ? cipher : FieldCipher.shared();
    }

    /** All saved notes of one patient (key -> text). Missing keys are simply absent. */
    public Map<String, String> load(User actor, int patientId) throws DataAccessException, AccessDeniedException {

        ClinicalAccess.require(this, actor, patientId, Mode.READ, "patient_health_info");

        Map<String, String> encrypted = execute(con -> {
            Map<String, String> map = new HashMap<>();
            try (PreparedStatement ps = con.prepareStatement(
                    "SELECT field_key, field_value FROM patient_health_info WHERE patient_id = ?")) {
                ps.setInt(1, patientId);
                try (ResultSet rs = ps.executeQuery()) {
                    while (rs.next()) {
                        map.put(rs.getString(1), rs.getString(2));
                    }
                }
            }
            return map;
        });

        Map<String, String> result = new HashMap<>();
        for (Map.Entry<String, String> e : encrypted.entrySet()) {
            result.put(e.getKey(), cipher().decrypt(e.getValue()));
        }
        audit.log(actor, AuditDAO.RECORD_READ, "patient_health_info", String.valueOf(patientId),
                result.size() + " note(s) read", true);
        return result;
    }

    /** Saves every given key (insert or update) in one transaction. */
    public void save(User actor, int patientId, Map<String, String> values)
            throws DataAccessException, AccessDeniedException {

        ClinicalAccess.require(this, actor, patientId, Mode.WRITE_HEALTH, "patient_health_info");

        String sql = "INSERT INTO patient_health_info (patient_id, field_key, field_value) VALUES (?, ?, ?) "
                + "ON DUPLICATE KEY UPDATE field_value = VALUES(field_value)";

        inTransaction(con -> {
            try (PreparedStatement ps = con.prepareStatement(sql)) {
                for (Map.Entry<String, String> e : values.entrySet()) {
                    ps.setInt(1, patientId);
                    ps.setString(2, e.getKey());
                    ps.setString(3, cipher().encrypt(e.getValue() == null ? "" : e.getValue()));
                    ps.addBatch();
                }
                ps.executeBatch();
            }
            return null;
        });
        audit.log(actor, AuditDAO.RECORD_WRITE, "patient_health_info", String.valueOf(patientId),
                values.size() + " note(s) saved", true);
    }
}
