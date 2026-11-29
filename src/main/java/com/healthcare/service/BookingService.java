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

/** Everything a patient does with appointments: look up slots, book, list, cancel, rate. */
public class BookingService {

    private final AppointmentDAO appointments = new AppointmentDAO();
    private final DoctorDAO doctors = new DoctorDAO();
    private final FeedbackDAO feedback = new FeedbackDAO();
    private final PatientDashboardDAO dashboard = new PatientDashboardDAO();

    public List<DoctorInfo> listDoctors() throws DataAccessException {
        return doctors.findAll();
    }

    /** Free slots using the admin's "slot duration" setting. */
    public List<LocalTime> availableSlots(int doctorId, LocalDate date) throws DataAccessException {
        return appointments.getAvailableSlots(doctorId, date, slotMinutes());
    }

    public LocalDate nextAvailableDate(int doctorId, LocalDate from) throws DataAccessException {
        return appointments.findNextAvailableDate(doctorId, from, slotMinutes());
    }

    /** @return null if the doctor works then, else a message that explains when */
    public String checkAvailability(int doctorId, LocalDate date, LocalTime time) throws DataAccessException {
        return appointments.checkAvailability(doctorId, date, time);
    }

    /**
     * Books the slot. Two patients pressing the button at the same moment: the database accepts
     * one INSERT and rejects the other through its unique key.
     *
     * @throws SlotUnavailableException when booking is switched off, the doctor does not work then,
     *                                  or somebody else holds the slot
     */
    public void book(int patientId, int doctorId, LocalDate date, LocalTime time, String reason)
            throws SlotUnavailableException, DataAccessException {

        if (!SettingsService.isBookingEnabled()) {
            throw new SlotUnavailableException("Online booking is currently switched off by the administrator.");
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

    public List<AppointmentRecord> myAppointments(int patientId) throws DataAccessException {
        return appointments.getPatientAppointments(patientId);
    }

    public boolean cancel(int appointmentId, int patientId) throws DataAccessException {
        return appointments.cancel(appointmentId, patientId);
    }

    public FeedbackDAO.Result submitFeedback(int appointmentId, int patientId, int rating, String comments)
            throws DataAccessException {
        return feedback.submit(appointmentId, patientId, rating, comments);
    }

    public int[] dashboardCounts(int patientId) throws DataAccessException {
        return dashboard.getCounts(patientId);
    }

    public PatientDashboardDAO.NextAppointment nextAppointment(int patientId) throws DataAccessException {
        return dashboard.getNext(patientId);
    }

    private static int slotMinutes() {
        try {
            return Integer.parseInt(SettingsService.getSlotDuration().replaceAll("\\D", ""));
        } catch (NumberFormatException e) {
            return 30;
        }
    }
}
