package com.healthcare.dao;

import com.healthcare.exception.DataAccessException;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Timestamp;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Optional;

/**
 * DAO for the `users` and `patients` tables.
 * Passwords are never hashed or compared here: AuthService does that in Java with PBKDF2
 * and this class only stores / loads the finished hash text.
 */
public class UserDAO extends BaseDAO {

    /** Everything AuthService needs to check a login. */
    public static class LoginRow {
        public final int userId;
        public final String fullName;
        public final String email;
        public final String role;
        public final String passwordHash;
        public final LocalDateTime lockedUntil;   // null = not locked
        public final boolean mustChangePassword;

        public LoginRow(int userId, String fullName, String email, String role,
                        String passwordHash, LocalDateTime lockedUntil, boolean mustChangePassword) {
            this.userId = userId;
            this.fullName = fullName;
            this.email = email;
            this.role = role;
            this.passwordHash = passwordHash;
            this.lockedUntil = lockedUntil;
            this.mustChangePassword = mustChangePassword;
        }
    }

    /** Active user with this e-mail and role (password NOT compared here). */
    public Optional<LoginRow> findForLogin(String email, String role) throws DataAccessException {
        String sql = "SELECT user_id, full_name, email, role, password_hash, locked_until, must_change_password "
                + "FROM users WHERE email = ? AND role = ? AND status = 'Active'";
        return execute(con -> {
            try (PreparedStatement ps = con.prepareStatement(sql)) {
                ps.setString(1, email);
                ps.setString(2, role);
                try (ResultSet rs = ps.executeQuery()) {
                    return rs.next() ? Optional.of(mapLogin(rs)) : Optional.<LoginRow>empty();
                }
            }
        });
    }

    /** Active user with this e-mail, any role (used by the password reset). */
    public Optional<LoginRow> findActiveByEmail(String email) throws DataAccessException {
        String sql = "SELECT user_id, full_name, email, role, password_hash, locked_until, must_change_password "
                + "FROM users WHERE email = ? AND status = 'Active'";
        return execute(con -> {
            try (PreparedStatement ps = con.prepareStatement(sql)) {
                ps.setString(1, email);
                try (ResultSet rs = ps.executeQuery()) {
                    return rs.next() ? Optional.of(mapLogin(rs)) : Optional.<LoginRow>empty();
                }
            }
        });
    }

    public Optional<LoginRow> findById(int userId) throws DataAccessException {
        String sql = "SELECT user_id, full_name, email, role, password_hash, locked_until, must_change_password "
                + "FROM users WHERE user_id = ?";
        return execute(con -> {
            try (PreparedStatement ps = con.prepareStatement(sql)) {
                ps.setInt(1, userId);
                try (ResultSet rs = ps.executeQuery()) {
                    return rs.next() ? Optional.of(mapLogin(rs)) : Optional.<LoginRow>empty();
                }
            }
        });
    }

    /**
     * Counts one more failed login. When the counter reaches {@code maxAttempts} the account is
     * locked until {@code lockedUntil} and the counter starts again from zero.
     * Read-modify-write inside one transaction with the row locked, so parallel attempts cannot
     * slip past the limit.
     *
     * @return true when this failure locked the account
     */
    public boolean recordFailure(int userId, int maxAttempts, LocalDateTime lockedUntil) throws DataAccessException {
        return inTransaction(con -> {
            int attempts;
            try (PreparedStatement ps = con.prepareStatement(
                    "SELECT failed_attempts FROM users WHERE user_id = ? FOR UPDATE")) {
                ps.setInt(1, userId);
                try (ResultSet rs = ps.executeQuery()) {
                    if (!rs.next()) {
                        return false;
                    }
                    attempts = rs.getInt(1) + 1;
                }
            }
            boolean lock = attempts >= maxAttempts;
            if (lock) {
                try (PreparedStatement ps = con.prepareStatement(
                        "UPDATE users SET failed_attempts = 0, locked_until = ? WHERE user_id = ?")) {
                    ps.setTimestamp(1, Timestamp.valueOf(lockedUntil));
                    ps.setInt(2, userId);
                    ps.executeUpdate();
                }
            } else {
                try (PreparedStatement ps = con.prepareStatement(
                        "UPDATE users SET failed_attempts = ? WHERE user_id = ?")) {
                    ps.setInt(1, attempts);
                    ps.setInt(2, userId);
                    ps.executeUpdate();
                }
            }
            return lock;
        });
    }

    /** Successful login: counter back to zero, lock removed, optionally a stronger hash saved. */
    public void recordSuccess(int userId, String upgradedHash) throws DataAccessException {
        execute(con -> {
            if (upgradedHash == null) {
                try (PreparedStatement ps = con.prepareStatement(
                        "UPDATE users SET failed_attempts = 0, locked_until = NULL WHERE user_id = ?")) {
                    ps.setInt(1, userId);
                    ps.executeUpdate();
                }
            } else {
                try (PreparedStatement ps = con.prepareStatement(
                        "UPDATE users SET failed_attempts = 0, locked_until = NULL, password_hash = ? "
                                + "WHERE user_id = ?")) {
                    ps.setString(1, upgradedHash);
                    ps.setInt(2, userId);
                    ps.executeUpdate();
                }
            }
            return null;
        });
    }

    /**
     * Registers a new patient. One row in `users` and one in `patients` in a single TRANSACTION.
     *
     * @return true if registered, false if the e-mail already exists
     */
    public boolean registerPatient(String fullName, String email, String phone, String passwordHash,
                                   LocalDate dob, String gender, String bloodGroup, String address,
                                   String emergencyPhone) throws DataAccessException {

        String userSql = "INSERT INTO users (full_name, email, password_hash, phone, role) "
                + "VALUES (?, ?, ?, ?, 'Patient')";
        String patientSql = "INSERT INTO patients (patient_id, date_of_birth, gender, "
                + "blood_group, address, emergency_phone) VALUES (?, ?, ?, ?, ?, ?)";

        try {
            return inTransaction(con -> {
                int userId;
                try (PreparedStatement ps = con.prepareStatement(userSql, Statement.RETURN_GENERATED_KEYS)) {
                    ps.setString(1, fullName);
                    ps.setString(2, email);
                    ps.setString(3, passwordHash);
                    ps.setString(4, phone);
                    ps.executeUpdate();
                    try (ResultSet keys = ps.getGeneratedKeys()) {
                        keys.next();
                        userId = keys.getInt(1);
                    }
                }
                try (PreparedStatement ps = con.prepareStatement(patientSql)) {
                    ps.setInt(1, userId);
                    if (dob != null) {
                        ps.setDate(2, java.sql.Date.valueOf(dob));
                    } else {
                        ps.setNull(2, java.sql.Types.DATE);
                    }
                    ps.setString(3, gender);
                    ps.setString(4, bloodGroup);
                    ps.setString(5, (address == null || address.isEmpty()) ? null : address);
                    ps.setString(6, (emergencyPhone == null || emergencyPhone.isEmpty()) ? null : emergencyPhone);
                    ps.executeUpdate();
                }
                return true;
            });
        } catch (DataAccessException e) {
            if (e.isDuplicateKey()) {
                return false;
            }
            throw e;
        }
    }

    /**
     * Stores a new password hash, clears the temporary-password flag and any lock.
     *
     * @return true if one user was updated
     */
    public boolean updatePassword(int userId, String passwordHash, boolean mustChange) throws DataAccessException {
        return execute(con -> setPassword(con, userId, passwordHash, mustChange));
    }

    /** Same, inside a transaction the caller already owns. */
    static boolean setPassword(Connection con, int userId, String passwordHash, boolean mustChange)
            throws SQLException {
        try (PreparedStatement ps = con.prepareStatement(
                "UPDATE users SET password_hash = ?, must_change_password = ?, "
                        + "failed_attempts = 0, locked_until = NULL WHERE user_id = ?")) {
            ps.setString(1, passwordHash);
            ps.setBoolean(2, mustChange);
            ps.setInt(3, userId);
            return ps.executeUpdate() == 1;
        }
    }

    private static LoginRow mapLogin(ResultSet rs) throws SQLException {
        Timestamp locked = rs.getTimestamp("locked_until");
        return new LoginRow(rs.getInt("user_id"), rs.getString("full_name"), rs.getString("email"),
                rs.getString("role"), rs.getString("password_hash"),
                locked == null ? null : locked.toLocalDateTime(), rs.getBoolean("must_change_password"));
    }
}
