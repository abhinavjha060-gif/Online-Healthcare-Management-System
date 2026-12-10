package com.healthcare.service;

import com.healthcare.dao.DoctorAppointmentDAO;
import com.healthcare.dao.DoctorDAO;
import com.healthcare.dao.FeedbackDAO;
import com.healthcare.exception.DataAccessException;
import com.healthcare.model.PatientAppointment;

import java.util.List;

public class DoctorService {
    private final DoctorAppointmentDAO appointments = new DoctorAppointmentDAO();
    private final DoctorDAO doctors = new DoctorDAO();
    private final FeedbackDAO feedback = new FeedbackDAO();

    //returns the doctor's appointments
    public List<PatientAppointment> appointmentsOf(int doctorId) throws DataAccessException {
        return appointments.getForDoctor(doctorId);
    }

    //confirms an appointment
    public boolean confirm(int appointmentId, int doctorId) throws DataAccessException {
        return appointments.confirm(appointmentId, doctorId);
    }

    //cancels an appointment
    public boolean cancel(int appointmentId, int doctorId) throws DataAccessException {
        return appointments.cancel(appointmentId, doctorId);
    }

    //completes an appointment with diagnosis and prescription
    public boolean complete(int appointmentId, int doctorId, int patientId, String diagnosis, String prescription)
            throws DataAccessException {
        return appointments.complete(appointmentId, doctorId, patientId, diagnosis, prescription);
    }

    public void setAvailable(int doctorId, boolean available) throws DataAccessException {
        doctors.setAvailable(doctorId, available);
    }

    //returns the feedback of the doctor
    public List<FeedbackDAO.FeedbackItem> feedbackOf(int doctorId) throws DataAccessException {
        return feedback.getForDoctor(doctorId);
    }

    //returns the number of reviews and the average rating
    public double[] ratingSummary(int doctorId) throws DataAccessException {
        return feedback.getSummary(doctorId);
    }
}
