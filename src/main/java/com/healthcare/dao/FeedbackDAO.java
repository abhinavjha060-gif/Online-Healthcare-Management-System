package com.healthcare.dao;

import com.healthcare.exception.DataAccessException;

import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.util.ArrayList;
import java.util.List;

public class FeedbackDAO extends BaseDAO {
    public static class FeedbackItem {
        public final String patientName;
        public final int rating;
        public final String comments;

        public FeedbackItem(String patientName, int rating, String comments) {
            this.patientName = patientName;
            this.rating = rating;
            this.comments = comments == null ? "" : comments;
        }
    }

    public enum Result { SAVED, ALREADY_GIVEN, NOT_ALLOWED }

    //saves a patient's rating for a completed appointment
    public Result submit(int appointmentId, int patientId, int rating, String comments) throws DataAccessException {
        String sql = "INSERT INTO feedback (appointment_id, patient_id, doctor_id, rating, comments) "
                + "SELECT appointment_id, patient_id, doctor_id, ?, ? FROM appointments "
                + "WHERE appointment_id = ? AND patient_id = ? AND status = 'Completed'";
        try {
            return execute(con -> {
                try (PreparedStatement ps = con.prepareStatement(sql)) {
                    ps.setInt(1, rating);
                    ps.setString(2, (comments == null || comments.isEmpty()) ? null : comments);
                    ps.setInt(3, appointmentId);
                    ps.setInt(4, patientId);
                    return ps.executeUpdate() == 1 ? Result.SAVED : Result.NOT_ALLOWED;
                }
            });
        } catch (DataAccessException e) {
            if (e.isDuplicateKey()) {
                return Result.ALREADY_GIVEN;
            }
            throw e;
        }
    }

    //returns the feedback written for a doctor
    public List<FeedbackItem> getForDoctor(int doctorId) throws DataAccessException {
        String sql = "SELECT u.full_name, f.rating, f.comments FROM feedback f "
                + "JOIN users u ON u.user_id = f.patient_id WHERE f.doctor_id = ? "
                + "ORDER BY f.created_at DESC, f.feedback_id DESC";
        return execute(con -> {
            List<FeedbackItem> list = new ArrayList<>();
            try (PreparedStatement ps = con.prepareStatement(sql)) {
                ps.setInt(1, doctorId);
                try (ResultSet rs = ps.executeQuery()) {
                    while (rs.next()) {
                        list.add(new FeedbackItem(rs.getString("full_name"), rs.getInt("rating"),
                                rs.getString("comments")));
                    }
                }
            }
            return list;
        });
    }

    //returns the number of reviews and the average rating
    public double[] getSummary(int doctorId) throws DataAccessException {
        return execute(con -> {
            try (PreparedStatement ps = con.prepareStatement(
                    "SELECT COUNT(*), COALESCE(AVG(rating), 0) FROM feedback WHERE doctor_id = ?")) {
                ps.setInt(1, doctorId);
                try (ResultSet rs = ps.executeQuery()) {
                    rs.next();
                    return new double[]{rs.getInt(1), rs.getDouble(2)};
                }
            }
        });
    }
}
