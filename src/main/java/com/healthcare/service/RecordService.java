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

public class RecordService {
    private final MedicalRecordDAO records = new MedicalRecordDAO();
    private final PatientHealthDAO health = new PatientHealthDAO();
    private final PatientProfileDAO profiles = new PatientProfileDAO();

    //returns the medical history of a patient
    public List<MedicalRecordDAO.RecordItem> historyOf(User actor, int patientId)
            throws DataAccessException, AccessDeniedException {
        return records.getForPatient(actor, patientId);
    }

    //returns the records this doctor wrote for a patient
    public List<MedicalRecordDAO.RecordItem> myRecordsAbout(User doctor, int patientId)
            throws DataAccessException, AccessDeniedException {
        return records.getForDoctorAndPatient(doctor, patientId);
    }

    //returns the records the doctor may edit
    public List<MedicalRecordDAO.EditableRecord> editable(User doctor, int patientId)
            throws DataAccessException, AccessDeniedException {
        return records.getEditableRecords(doctor, patientId);
    }

    //returns the patients of a doctor
    public List<MedicalRecordDAO.PatientSummary> patientsOf(User doctor)
            throws DataAccessException, AccessDeniedException {
        return records.getPatientsOfDoctor(doctor);
    }

    //returns the consultation list of a patient
    public List<String[]> consultations(User actor, int patientId) throws DataAccessException, AccessDeniedException {
        return records.getConsultations(actor, patientId);
    }

    //adds a medical record
    public void addRecord(User doctor, int patientId, String diagnosis, String prescription, String notes)
            throws DataAccessException, AccessDeniedException {
        records.addRecord(doctor, patientId, diagnosis, prescription, notes);
    }

    //updates a medical record
    public boolean updateRecord(User doctor, int recordId, String diagnosis, String prescription, String notes)
            throws DataAccessException, AccessDeniedException {
        return records.updateRecord(doctor, recordId, diagnosis, prescription, notes);
    }

    //returns the health notes of a patient
    public Map<String, String> healthNotes(User actor, int patientId) throws DataAccessException, AccessDeniedException {
        return health.load(actor, patientId);
    }

    //saves the health notes of a patient
    public void saveHealthNotes(User actor, int patientId, Map<String, String> values)
            throws DataAccessException, AccessDeniedException {
        health.save(actor, patientId, values);
    }

    //returns the profile of a patient
    public PatientProfileDAO.Profile profile(User actor, int patientId)
            throws DataAccessException, AccessDeniedException {
        return profiles.load(actor, patientId);
    }

    //saves the profile of a patient
    public PatientProfileDAO.Result saveProfile(User actor, int patientId, String name, String email, String phone,
                                                LocalDate dob, String gender, String bloodGroup, String address,
                                                String emergencyPhone)
            throws DataAccessException, AccessDeniedException {
        return profiles.save(actor, patientId, name, email, phone, dob, gender, bloodGroup, address, emergencyPhone);
    }
}
