package com.healthcare.dao;

import com.healthcare.exception.DataAccessException;
import com.healthcare.model.AppointmentStatus;

import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

public class AnalyticsDAO extends BaseDAO {
    public static class DoctorStat {
        public final String doctorName;
        public final String specialization;
        public final int totalAppointments;
        public final int completed;
        public final String avgRating;

        public DoctorStat(String doctorName, String specialization,
                          int totalAppointments, int completed, String avgRating) {
            this.doctorName = doctorName;
            this.specialization = specialization;
            this.totalAppointments = totalAppointments;
            this.completed = completed;
            this.avgRating = avgRating;
        }
    }

    public int[] getTotals() throws DataAccessException {
        return counts("SELECT (SELECT COUNT(*) FROM users), (SELECT COUNT(*) FROM doctors), "
                + "(SELECT COUNT(*) FROM patients), (SELECT COUNT(*) FROM appointments)");
    }

    //returns the totals shown on the admin dashboard
    public int[] getDashboardCounts() throws DataAccessException {
        return counts("SELECT (SELECT COUNT(*) FROM users), "
                + "(SELECT COUNT(*) FROM appointments WHERE appointment_date = CURDATE()), "
                + "(SELECT COUNT(*) FROM doctors), (SELECT COUNT(*) FROM patients)");
    }

    //runs a count query and returns the numbers
    private int[] counts(String sql) throws DataAccessException {
        return execute(con -> {
            try (PreparedStatement ps = con.prepareStatement(sql); ResultSet rs = ps.executeQuery()) {
                rs.next();
                return new int[]{rs.getInt(1), rs.getInt(2), rs.getInt(3), rs.getInt(4)};
            }
        });
    }

    //returns the number of appointments per status
    public Map<AppointmentStatus, Integer> getStatusCounts() throws DataAccessException {
        return execute(con -> {
            Map<AppointmentStatus, Integer> map = new EnumMap<>(AppointmentStatus.class);
            for (AppointmentStatus s : AppointmentStatus.values()) {
                map.put(s, 0);
            }
            try (PreparedStatement ps = con.prepareStatement(
                    "SELECT status, COUNT(*) AS total FROM appointments GROUP BY status");
                 ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    AppointmentStatus status = AppointmentStatus.fromLabel(rs.getString("status"));
                    if (status != null) {
                        map.put(status, rs.getInt("total"));
                    }
                }
            }
            return map;
        });
    }

    //returns appointments, completed visits and rating per doctor
    public List<DoctorStat> getDoctorStats() throws DataAccessException {
        String sql = "SELECT doctor_name, specialization, total_appointments, completed, avg_rating "
                + "FROM v_doctor_performance ORDER BY total_appointments DESC, doctor_name";
        return execute(con -> {
            List<DoctorStat> list = new ArrayList<>();
            try (PreparedStatement ps = con.prepareStatement(sql); ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    double rating = rs.getDouble("avg_rating");
                    boolean noRating = rs.wasNull();
                    list.add(new DoctorStat(rs.getString("doctor_name"), rs.getString("specialization"),
                            rs.getInt("total_appointments"), rs.getInt("completed"),
                            noRating ? "-" : String.format("%.2f", rating)));
                }
            }
            return list;
        });
    }
}
