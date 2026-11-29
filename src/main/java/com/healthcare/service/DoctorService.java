package com.healthcare.service;

import com.healthcare.dao.DoctorAppointmentDAO;
import com.healthcare.dao.DoctorDAO;
import com.healthcare.dao.FeedbackDAO;
import com.healthcare.exception.DataAccessException;
import com.healthcare.model.PatientAppointment;

import java.util.List;

/** What the doctor screens need besides the clinical records (those are in RecordService). */
public class DoctorService {

    private final DoctorAppointmentDAO appointments = new DoctorAppointmentDAO();
    private final DoctorDAO doctors = new DoctorDAO();
    private final FeedbackDAO feedback = new FeedbackDAO();

    public List<PatientAppointment> appointmentsOf(int doctorId) throws DataAccessException {
        return appointments.getForDoctor(doctorId);
    }

    public boolean confirm(int appointmentId, int doctorId) throws DataAccessException {
        return appointments.confirm(appointmentId, doctorId);
    }

    public boolean cancel(int appointmentId, int doctorId) throws DataAccessException {
        return appointments.cancel(appointmentId, doctorId);
    }

    public boolean complete(int appointmentId, int doctorId, int patientId, String diagnosis, String prescription)
            throws DataAccessException {
        return appointments.complete(appointmentId, doctorId, patientId, diagnosis, prescription);
    }

    public void setAvailable(int doctorId, boolean available) throws DataAccessException {
        doctors.setAvailable(doctorId, available);
    }

    public List<FeedbackDAO.FeedbackItem> feedbackOf(int doctorId) throws DataAccessException {
        return feedback.getForDoctor(doctorId);
    }

    /** @return {number of reviews, average rating} */
    public double[] ratingSummary(int doctorId) throws DataAccessException {
        return feedback.getSummary(doctorId);
    }
}
