package com.healthcare.service;

import com.healthcare.dao.AppointmentDAO;
import com.healthcare.dao.DoctorDAO;
import com.healthcare.dao.FeedbackDAO;
import com.healthcare.dao.PatientDashboardDAO;
import com.healthcare.exception.DataAccessException;
import com.healthcare.exception.SlotUnavailableException;
import com.healthcare.model.AppointmentRecord;
import com.healthcare.model.DoctorInfo;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;

public class BookingService {
    private final AppointmentDAO appointments = new AppointmentDAO();
    private final DoctorDAO doctors = new DoctorDAO();
    private final FeedbackDAO feedback = new FeedbackDAO();
    private final PatientDashboardDAO dashboard = new PatientDashboardDAO();

    //returns all doctors
    public List<DoctorInfo> listDoctors() throws DataAccessException {
        return doctors.findAll();
    }

    //returns the free slots of a doctor on one date
    public List<LocalTime> availableSlots(int doctorId, LocalDate date) throws DataAccessException {
        return appointments.getAvailableSlots(doctorId, date, slotMinutes());
    }

    //returns the next date with a free slot
    public LocalDate nextAvailableDate(int doctorId, LocalDate from) throws DataAccessException {
        return appointments.findNextAvailableDate(doctorId, from, slotMinutes());
    }

    //checks if the doctor works at that date and time
    public String checkAvailability(int doctorId, LocalDate date, LocalTime time) throws DataAccessException {
        return appointments.checkAvailability(doctorId, date, time);
    }

    //books an appointment if booking is on and the slot is free
    public void book(int patientId, int doctorId, LocalDate date, LocalTime time, String reason)
            throws SlotUnavailableException, DataAccessException {
        if (!SettingsService.isBookingEnabled()) {
            throw new SlotUnavailableException("Online booking is currently switched off by the administrator.");
        }
        if (date.isBefore(LocalDate.now())
                || (date.equals(LocalDate.now()) && !time.isAfter(LocalTime.now()))) {
            throw new SlotUnavailableException("You cannot book an appointment in the past.");
        }
        String notAvailable = appointments.checkAvailability(doctorId, date, time);
        if (notAvailable != null) {
            throw new SlotUnavailableException(notAvailable);
        }
        String result = appointments.book(patientId, doctorId, date, time, reason);
        if (!AppointmentDAO.BOOKED.equals(result)) {
            throw new SlotUnavailableException("That slot is already booked. Please choose another time.");
        }
    }

    //returns the patient's appointments
    public List<AppointmentRecord> myAppointments(int patientId) throws DataAccessException {
        return appointments.getPatientAppointments(patientId);
    }

    //cancels the patient's appointment
    public boolean cancel(int appointmentId, int patientId) throws DataAccessException {
        if (!SettingsService.isCancellationEnabled()) {
            throw new DataAccessException("Online cancellation is currently switched off by the administrator.");
        }
        return appointments.cancel(appointmentId, patientId);
    }

    //saves the patient's rating
    public FeedbackDAO.Result submitFeedback(int appointmentId, int patientId, int rating, String comments)
            throws DataAccessException {
        return feedback.submit(appointmentId, patientId, rating, comments);
    }

    //returns the counts for the patient dashboard
    public int[] dashboardCounts(int patientId) throws DataAccessException {
        return dashboard.getCounts(patientId);
    }

    //returns the patient's next appointment
    public PatientDashboardDAO.NextAppointment nextAppointment(int patientId) throws DataAccessException {
        return dashboard.getNext(patientId);
    }

    //reads the slot length in minutes from the settings
    private static int slotMinutes() {
        try {
            return Integer.parseInt(SettingsService.getSlotDuration().replaceAll("\\D", ""));
        } catch (NumberFormatException e) {
            return 30;
        }
    }
}
