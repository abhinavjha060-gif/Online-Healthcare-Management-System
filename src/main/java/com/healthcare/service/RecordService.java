package com.healthcare.service;

import com.healthcare.dao.MedicalRecordDAO;
import com.healthcare.dao.PatientHealthDAO;
import com.healthcare.dao.PatientProfileDAO;
import com.healthcare.exception.AccessDeniedException;
import com.healthcare.exception.DataAccessException;
import com.healthcare.model.User;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

/**
 * Clinical data: medical records, health notes and the patient profile.
 * Every call names the ACTING user; the DAOs enforce who may see what and write the audit log.
 */
public class RecordService {

    private final MedicalRecordDAO records = new MedicalRecordDAO();
    private final PatientHealthDAO health = new PatientHealthDAO();
    private final PatientProfileDAO profiles = new PatientProfileDAO();

    public List<MedicalRecordDAO.RecordItem> historyOf(User actor, int patientId)
            throws DataAccessException, AccessDeniedException {
        return records.getForPatient(actor, patientId);
    }

    public List<MedicalRecordDAO.RecordItem> myRecordsAbout(User doctor, int patientId)
            throws DataAccessException, AccessDeniedException {
        return records.getForDoctorAndPatient(doctor, patientId);
    }

    public List<MedicalRecordDAO.EditableRecord> editable(User doctor, int patientId)
            throws DataAccessException, AccessDeniedException {
        return records.getEditableRecords(doctor, patientId);
    }

    public List<MedicalRecordDAO.PatientSummary> patientsOf(User doctor)
            throws DataAccessException, AccessDeniedException {
        return records.getPatientsOfDoctor(doctor);
    }

    public List<String[]> consultations(User actor, int patientId) throws DataAccessException, AccessDeniedException {
        return records.getConsultations(actor, patientId);
    }

    public void addRecord(User doctor, int patientId, String diagnosis, String prescription, String notes)
            throws DataAccessException, AccessDeniedException {
        records.addRecord(doctor, patientId, diagnosis, prescription, notes);
    }

    public boolean updateRecord(User doctor, int recordId, String diagnosis, String prescription, String notes)
            throws DataAccessException, AccessDeniedException {
        return records.updateRecord(doctor, recordId, diagnosis, prescription, notes);
    }

    public Map<String, String> healthNotes(User actor, int patientId) throws DataAccessException, AccessDeniedException {
        return health.load(actor, patientId);
    }

    public void saveHealthNotes(User actor, int patientId, Map<String, String> values)
            throws DataAccessException, AccessDeniedException {
        health.save(actor, patientId, values);
    }

    public PatientProfileDAO.Profile profile(User actor, int patientId)
            throws DataAccessException, AccessDeniedException {
        return profiles.load(actor, patientId);
    }

    public PatientProfileDAO.Result saveProfile(User actor, int patientId, String name, String email, String phone,
                                                LocalDate dob, String gender, String bloodGroup, String address,
                                                String emergencyPhone)
            throws DataAccessException, AccessDeniedException {
        return profiles.save(actor, patientId, name, email, phone, dob, gender, bloodGroup, address, emergencyPhone);
    }
}
