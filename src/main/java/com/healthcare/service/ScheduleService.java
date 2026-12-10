package com.healthcare.service;

import com.healthcare.dao.ScheduleDAO;

import com.healthcare.exception.DataAccessException;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.List;
import java.util.Locale;

public class ScheduleService {
    private static final DateTimeFormatter UI_FORMAT =
            DateTimeFormatter.ofPattern("hh:mm a", Locale.ENGLISH);

    private final ScheduleDAO dao = new ScheduleDAO();

    //checks and saves one day of the schedule, returns an error text or null
    public String save(int doctorId, String day, String startText, String endText,
                       boolean available) throws DataAccessException {
        if (!available) {
            dao.clearDay(doctorId, day);
            return null;
        }

        LocalTime start;
        LocalTime end;
        try {
            start = LocalTime.parse(startText, UI_FORMAT);
            end = LocalTime.parse(endText, UI_FORMAT);
        } catch (DateTimeParseException e) {
            return "Please choose valid start and end times.";
        }

        if (!start.isBefore(end)) {
            return "End time must be after the start time.";
        }

        dao.saveDay(doctorId, day, start, end);
        return null;
    }

    //returns the weekly schedule
    public List<ScheduleDAO.Slot> weeklySchedule(int doctorId) throws DataAccessException {
        return dao.getForDoctor(doctorId);
    }

    //formats a time for the drop-downs
    public static String format(LocalTime time) {
        return time.format(UI_FORMAT);
    }
}
