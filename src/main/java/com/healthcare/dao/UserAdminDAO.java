package com.healthcare.dao;

import com.healthcare.exception.DataAccessException;

import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

public class UserAdminDAO extends BaseDAO implements Repository<UserAdminDAO.UserRow, Integer> {
    public static class UserRow {
        public final int id;
        public final String name;
        public final String email;
        public final String role;
        public final String status;

        public UserRow(int id, String name, String email, String role, String status) {
            this.id = id;
            this.name = name;
            this.email = email;
            this.role = role;
            this.status = status;
        }
    }

    public enum Result { OK, EMAIL_EXISTS, NOT_FOUND }

    //converts one result row into a user row
    private static UserRow map(ResultSet rs) throws SQLException {
        return new UserRow(rs.getInt("user_id"), rs.getString("full_name"), rs.getString("email"),
                rs.getString("role"), rs.getString("status"));
    }

    //returns all users
    @Override
    public List<UserRow> findAll() throws DataAccessException {
        return execute(con -> {
            List<UserRow> list = new ArrayList<>();
            try (PreparedStatement ps = con.prepareStatement(
                    "SELECT user_id, full_name, email, role, status FROM users ORDER BY user_id");
                 ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    list.add(map(rs));
                }
            }
            return list;
        });
    }

    //returns one user by id
    @Override
    public Optional<UserRow> findById(Integer userId) throws DataAccessException {
        return execute(con -> {
            try (PreparedStatement ps = con.prepareStatement(
                    "SELECT user_id, full_name, email, role, status FROM users WHERE user_id = ?")) {
                ps.setInt(1, userId);
                try (ResultSet rs = ps.executeQuery()) {
                    return rs.next() ? Optional.of(map(rs)) : Optional.<UserRow>empty();
                }
            }
        });
    }

    //adds a user with a temporary password
    public Result addUser(String name, String email, String role, String specialization,
                          String temporaryPasswordHash) throws DataAccessException {
        String userSql = "INSERT INTO users (full_name, email, password_hash, role, must_change_password) "
                + "VALUES (?, ?, ?, ?, TRUE)";
        try {
            return inTransaction(con -> {
                int userId;
                try (PreparedStatement ps = con.prepareStatement(userSql, Statement.RETURN_GENERATED_KEYS)) {
                    ps.setString(1, name);
                    ps.setString(2, email);
                    ps.setString(3, temporaryPasswordHash);
                    ps.setString(4, role);
                    ps.executeUpdate();
                    try (ResultSet keys = ps.getGeneratedKeys()) {
                        keys.next();
                        userId = keys.getInt(1);
                    }
                }
                if (role.equals("Doctor")) {
                    try (PreparedStatement ps = con.prepareStatement(
                            "INSERT INTO doctors (doctor_id, specialization, license_no) VALUES (?, ?, ?)")) {
                        ps.setInt(1, userId);
                        ps.setString(2, specialization);
                        ps.setString(3, "LIC-" + userId);
                        ps.executeUpdate();
                    }
                } else if (role.equals("Patient")) {
                    try (PreparedStatement ps = con.prepareStatement(
                            "INSERT INTO patients (patient_id) VALUES (?)")) {
                        ps.setInt(1, userId);
                        ps.executeUpdate();
                    }
                }
                return Result.OK;
            });
        } catch (DataAccessException e) {
            if (e.isDuplicateKey()) {
                return Result.EMAIL_EXISTS;
            }
            throw e;
        }
    }

    //changes the name and email of a user
    public Result updateUser(int userId, String name, String email) throws DataAccessException {
        try {
            return execute(con -> {
                try (PreparedStatement ps = con.prepareStatement(
                        "UPDATE users SET full_name = ?, email = ? WHERE user_id = ?")) {
                    ps.setString(1, name);
                    ps.setString(2, email);
                    ps.setInt(3, userId);
                    ps.executeUpdate();
                }
                return Result.OK;
            });
        } catch (DataAccessException e) {
            if (e.isDuplicateKey()) {
                return Result.EMAIL_EXISTS;
            }
            throw e;
        }
    }

    //activates or deactivates a user
    public boolean setStatus(int userId, String status) throws DataAccessException {
        return execute(con -> {
            try (PreparedStatement ps = con.prepareStatement("UPDATE users SET status = ? WHERE user_id = ?")) {
                ps.setString(1, status);
                ps.setInt(2, userId);
                return ps.executeUpdate() == 1;
            }
        });
    }

    //checks if the user wrote or owns any medical records (deleting the user would destroy them)
    public boolean hasClinicalRecords(int userId) throws DataAccessException {
        return execute(con -> {
            try (PreparedStatement ps = con.prepareStatement(
                    "SELECT COUNT(*) FROM medical_records WHERE patient_id = ? OR doctor_id = ?")) {
                ps.setInt(1, userId);
                ps.setInt(2, userId);
                try (ResultSet rs = ps.executeQuery()) {
                    rs.next();
                    return rs.getInt(1) > 0;
                }
            }
        });
    }

    //deletes a user
    public boolean delete(int userId) throws DataAccessException {
        return execute(con -> {
            try (PreparedStatement ps = con.prepareStatement("DELETE FROM users WHERE user_id = ?")) {
                ps.setInt(1, userId);
                return ps.executeUpdate() == 1;
            }
        });
    }
}
