package com.healthcare.dao;

import com.healthcare.exception.DataAccessException;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;

public class ScheduleDAO extends BaseDAO {
    public static class Slot {
        public final String day;
        public final LocalTime start;
        public final LocalTime end;

        public Slot(String day, LocalTime start, LocalTime end) {
            this.day = day;
            this.start = start;
            this.end = end;
        }
    }

    //returns the doctor's weekly schedule
    public List<Slot> getForDoctor(int doctorId) throws DataAccessException {
        String sql = "SELECT day_of_week, start_time, end_time FROM doctor_schedules WHERE doctor_id = ? "
                + "ORDER BY FIELD(day_of_week, 'Monday','Tuesday','Wednesday',"
                + "'Thursday','Friday','Saturday','Sunday'), start_time";
        return execute(con -> {
            List<Slot> list = new ArrayList<>();
            try (PreparedStatement ps = con.prepareStatement(sql)) {
                ps.setInt(1, doctorId);
                try (ResultSet rs = ps.executeQuery()) {
                    while (rs.next()) {
                        list.add(new Slot(rs.getString("day_of_week"),
                                rs.getTime("start_time").toLocalTime(), rs.getTime("end_time").toLocalTime()));
                    }
                }
            }
            return list;
        });
    }

    //saves the working hours of one day
    public void saveDay(int doctorId, String day, LocalTime start, LocalTime end) throws DataAccessException {
        inTransaction(con -> {
            deleteDay(con, doctorId, day);
            try (PreparedStatement ps = con.prepareStatement(
                    "INSERT INTO doctor_schedules (doctor_id, day_of_week, start_time, end_time) "
                            + "VALUES (?, ?, ?, ?)")) {
                ps.setInt(1, doctorId);
                ps.setString(2, day);
                ps.setTime(3, java.sql.Time.valueOf(start));
                ps.setTime(4, java.sql.Time.valueOf(end));
                ps.executeUpdate();
            }
            return null;
        });
    }

    //removes the working hours of one day
    public void clearDay(int doctorId, String day) throws DataAccessException {
        execute(con -> {
            deleteDay(con, doctorId, day);
            return null;
        });
    }

    //deletes the rows of one day
    private void deleteDay(Connection con, int doctorId, String day) throws SQLException {
        try (PreparedStatement ps = con.prepareStatement(
                "DELETE FROM doctor_schedules WHERE doctor_id = ? AND day_of_week = ?")) {
            ps.setInt(1, doctorId);
            ps.setString(2, day);
            ps.executeUpdate();
        }
    }
}
