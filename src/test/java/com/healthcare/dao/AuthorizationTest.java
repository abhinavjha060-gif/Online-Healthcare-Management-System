package com.healthcare.dao;

import com.healthcare.DbTestBase;
import com.healthcare.exception.AccessDeniedException;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

/** Who may read clinical data, and that every refusal is written to audit_log. */
class AuthorizationTest extends DbTestBase {

    private final MedicalRecordDAO records = new MedicalRecordDAO();
    private final PatientHealthDAO health = new PatientHealthDAO();
    private final PatientProfileDAO profiles = new PatientProfileDAO();

    @Test
    void patientReadsOwnRecordsDecrypted() throws Exception {
        List<MedicalRecordDAO.RecordItem> list = records.getForPatient(PATIENT_5, 5);
        assertFalse(list.isEmpty());
        assertTrue(list.stream().anyMatch(r -> r.diagnosis.equals("Viral fever")));
        assertTrue(auditCount("RECORD_READ", 5) >= 1);
    }

    @Test
    void clinicalTextIsStoredEncrypted() throws Exception {
        String raw = queryString("SELECT diagnosis FROM medical_records WHERE patient_id = 5 LIMIT 1");
        assertNotNull(raw);
        assertNotEquals("Viral fever", raw);
        assertFalse(raw.contains("fever"));
    }

    @Test
    void patientCannotReadAnotherPatientsRecords() throws Exception {
        int before = auditCount("ACCESS_DENIED", 6);
        assertThrows(AccessDeniedException.class, () -> records.getForPatient(PATIENT_6, 5));
        assertThrows(AccessDeniedException.class, () -> health.load(PATIENT_6, 5));
        assertThrows(AccessDeniedException.class, () -> profiles.load(PATIENT_6, 5));
        assertEquals(before + 3, auditCount("ACCESS_DENIED", 6));
    }

    @Test
    void doctorWithoutAppointmentIsDenied() throws Exception {
        int before = auditCount("ACCESS_DENIED", 4);
        // doctor 4 has no appointment with patient 5
        assertThrows(AccessDeniedException.class, () -> records.getForPatient(DOCTOR_4, 5));
        assertThrows(AccessDeniedException.class,
                () -> records.addRecord(DOCTOR_4, 5, "x", "y", "z"));
        assertEquals(before + 2, auditCount("ACCESS_DENIED", 4));
    }

    @Test
    void doctorWithAppointmentMayReadAndWrite() throws Exception {
        assertFalse(records.getForPatient(DOCTOR_2, 5).isEmpty());
        records.addRecord(DOCTOR_2, 5, "Seasonal allergy", "Cetirizine", "Avoid dust");
        assertTrue(records.getEditableRecords(DOCTOR_2, 5).stream()
                .anyMatch(r -> r.diagnosis.equals("Seasonal allergy")));
        assertTrue(auditCount("RECORD_WRITE", 2) >= 1);
    }

    @Test
    void cancelledAppointmentDoesNotGiveAccess() throws Exception {
        exec("INSERT INTO appointments (patient_id, doctor_id, appointment_date, appointment_time, reason, status) "
                + "VALUES (7, 4, CURDATE() + INTERVAL 20 DAY, '12:00:00', 'cancelled one', 'Cancelled')");
        assertThrows(AccessDeniedException.class, () -> records.getForPatient(DOCTOR_4, 7));
    }

    @Test
    void doctorsPatientListOnlyHasPatientsWithALiveAppointment() throws Exception {
        List<MedicalRecordDAO.PatientSummary> mine = records.getPatientsOfDoctor(DOCTOR_2);
        assertTrue(mine.stream().anyMatch(p -> p.patientId == 5));
        assertThrows(AccessDeniedException.class, () -> records.getPatientsOfDoctor(PATIENT_5));
        assertThrows(AccessDeniedException.class, () -> records.getPatientsOfDoctor(ADMIN));
    }

    @Test
    void adminIsDeniedAllClinicalContent() throws Exception {
        int before = auditCount("ACCESS_DENIED", 1);
        assertThrows(AccessDeniedException.class, () -> records.getForPatient(ADMIN, 5));
        assertThrows(AccessDeniedException.class, () -> records.getConsultations(ADMIN, 5));
        assertThrows(AccessDeniedException.class, () -> health.load(ADMIN, 5));
        assertThrows(AccessDeniedException.class, () -> health.save(ADMIN, 5, Map.of("conditions", "x")));
        assertEquals(before + 4, auditCount("ACCESS_DENIED", 1));
    }

    @Test
    void healthNotesRoundTripAndAreEncrypted() throws Exception {
        health.save(PATIENT_6, 6, Map.of(PatientHealthDAO.EMERGENCY_NAME, "Sunita Singh"));
        assertEquals("Sunita Singh", health.load(PATIENT_6, 6).get(PatientHealthDAO.EMERGENCY_NAME));
        String raw = queryString("SELECT field_value FROM patient_health_info "
                + "WHERE patient_id = 6 AND field_key = 'emergency_name'");
        assertNotEquals("Sunita Singh", raw);
    }

    @Test
    void patientMayNotWriteMedicalRecords() {
        assertThrows(AccessDeniedException.class, () -> records.addRecord(PATIENT_5, 5, "self", "", ""));
    }
}
