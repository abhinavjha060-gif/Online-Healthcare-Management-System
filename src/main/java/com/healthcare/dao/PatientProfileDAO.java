package com.healthcare.dao;

import com.healthcare.dao.ClinicalAccess.Mode;
import com.healthcare.exception.AccessDeniedException;
import com.healthcare.exception.DataAccessException;
import com.healthcare.model.User;

import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.Types;
import java.time.LocalDate;

/** DAO for the patient's own profile (`users` + `patients` tables), checked per acting user. */
public class PatientProfileDAO extends BaseDAO {

    /** The profile fields that exist in the database. */
    public static class Profile {
        public final int patientId;
        public final String fullName;
        public final String email;
        public final String phone;
        public final LocalDate dateOfBirth;
        public final String gender;
        public final String bloodGroup;
        public final String address;
        public final String emergencyPhone;
        public final LocalDate memberSince;

        public Profile(int patientId, String fullName, String email, String phone,
                       LocalDate dateOfBirth, String gender, String bloodGroup,
                       String address, String emergencyPhone, LocalDate memberSince) {
            this.patientId = patientId;
            this.fullName = fullName;
            this.email = email;
            this.phone = phone == null ? "" : phone;
            this.dateOfBirth = dateOfBirth;
            this.gender = gender;
            this.bloodGroup = bloodGroup;
            this.address = address == null ? "" : address;
            this.emergencyPhone = emergencyPhone == null ? "" : emergencyPhone;
            this.memberSince = memberSince;
        }
    }

    public enum Result { SAVED, EMAIL_EXISTS, NOT_FOUND }

    private final AuditDAO audit = new AuditDAO();

    /** @return the profile, or null if there is no such patient */
    public Profile load(User actor, int patientId) throws DataAccessException, AccessDeniedException {

        ClinicalAccess.require(this, actor, patientId, Mode.READ, "patient_profile");

        String sql = "SELECT u.user_id, u.full_name, u.email, u.phone, u.created_at, "
                + "p.date_of_birth, p.gender, p.blood_group, p.address, p.emergency_phone "
                + "FROM users u LEFT JOIN patients p ON p.patient_id = u.user_id WHERE u.user_id = ?";

        Profile profile = execute(con -> {
            try (PreparedStatement ps = con.prepareStatement(sql)) {
                ps.setInt(1, patientId);
                try (ResultSet rs = ps.executeQuery()) {
                    if (!rs.next()) {
                        return null;
                    }
                    java.sql.Date dob = rs.getDate("date_of_birth");
                    java.sql.Timestamp created = rs.getTimestamp("created_at");
                    return new Profile(rs.getInt("user_id"), rs.getString("full_name"), rs.getString("email"),
                            rs.getString("phone"), dob == null ? null : dob.toLocalDate(),
                            rs.getString("gender"), rs.getString("blood_group"), rs.getString("address"),
                            rs.getString("emergency_phone"),
                            created == null ? null : created.toLocalDateTime().toLocalDate());
                }
            }
        });
        audit.log(actor, AuditDAO.RECORD_READ, "patient_profile", String.valueOf(patientId), "profile read", true);
        return profile;
    }

    /** Updates `users` and `patients` together (one transaction). Only the patient themself may do this. */
    public Result save(User actor, int patientId, String fullName, String email, String phone,
                       LocalDate dob, String gender, String bloodGroup, String address, String emergencyPhone)
            throws DataAccessException, AccessDeniedException {

        ClinicalAccess.require(this, actor, patientId, Mode.WRITE_PROFILE, "patient_profile");

        String userSql = "UPDATE users SET full_name = ?, email = ?, phone = ? WHERE user_id = ?";

        // INSERT ... ON DUPLICATE KEY keeps working for admin-created patients without a row in `patients`.
        String patientSql = "INSERT INTO patients "
                + "(patient_id, date_of_birth, gender, blood_group, address, emergency_phone) "
                + "VALUES (?, ?, ?, ?, ?, ?) "
                + "ON DUPLICATE KEY UPDATE date_of_birth = VALUES(date_of_birth), "
                + "gender = VALUES(gender), blood_group = VALUES(blood_group), "
                + "address = VALUES(address), emergency_phone = VALUES(emergency_phone)";

        try {
            inTransaction(con -> {
                try (PreparedStatement ps = con.prepareStatement(userSql)) {
                    ps.setString(1, fullName);
                    ps.setString(2, email);
                    ps.setString(3, phone);
                    ps.setInt(4, patientId);
                    ps.executeUpdate();
                }
                try (PreparedStatement ps = con.prepareStatement(patientSql)) {
                    ps.setInt(1, patientId);
                    if (dob != null) {
                        ps.setDate(2, java.sql.Date.valueOf(dob));
                    } else {
                        ps.setNull(2, Types.DATE);
                    }
                    ps.setString(3, blank(gender));
                    ps.setString(4, blank(bloodGroup));
                    ps.setString(5, blank(address));
                    ps.setString(6, blank(emergencyPhone));
                    ps.executeUpdate();
                }
                return null;
            });
        } catch (DataAccessException e) {
            if (e.isDuplicateKey()) {
                return Result.EMAIL_EXISTS;
            }
            throw e;
        }
        audit.log(actor, AuditDAO.RECORD_WRITE, "patient_profile", String.valueOf(patientId), "profile saved", true);
        return Result.SAVED;
    }

    private static String blank(String s) {
        return (s == null || s.trim().isEmpty()) ? null : s.trim();
    }
}
