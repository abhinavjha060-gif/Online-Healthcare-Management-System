package com.healthcare.dao;

import com.healthcare.exception.DataAccessException;
import com.healthcare.model.DoctorInfo;

import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/** DAO for doctors: reads from the `doctors` and `users` tables (a JOIN). */
public class DoctorDAO extends BaseDAO implements Repository<DoctorInfo, Integer> {

    private static final String SELECT = "SELECT d.doctor_id, u.full_name, d.specialization "
            + "FROM doctors d JOIN users u ON u.user_id = d.doctor_id WHERE u.status = 'Active' ";

    @Override
    public List<DoctorInfo> findAll() throws DataAccessException {
        return execute(con -> {
            List<DoctorInfo> doctors = new ArrayList<>();
            try (PreparedStatement ps = con.prepareStatement(SELECT + "ORDER BY u.full_name");
                 ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    doctors.add(new DoctorInfo(rs.getInt(1), rs.getString(2), rs.getString(3)));
                }
            }
            return doctors;
        });
    }

    @Override
    public Optional<DoctorInfo> findById(Integer doctorId) throws DataAccessException {
        return execute(con -> {
            try (PreparedStatement ps = con.prepareStatement(SELECT + "AND d.doctor_id = ?")) {
                ps.setInt(1, doctorId);
                try (ResultSet rs = ps.executeQuery()) {
                    return rs.next()
                            ? Optional.of(new DoctorInfo(rs.getInt(1), rs.getString(2), rs.getString(3)))
                            : Optional.<DoctorInfo>empty();
                }
            }
        });
    }

    /** Kept for the existing screens. */
    public List<DoctorInfo> getAllDoctors() throws DataAccessException {
        return findAll();
    }

    /** @return the doctor's speciality (empty text if the doctor has no row yet) */
    public String getSpecialization(int doctorId) throws DataAccessException {
        return execute(con -> {
            try (PreparedStatement ps = con.prepareStatement(
                    "SELECT specialization FROM doctors WHERE doctor_id = ?")) {
                ps.setInt(1, doctorId);
                try (ResultSet rs = ps.executeQuery()) {
                    return rs.next() ? rs.getString(1) : "";
                }
            }
        });
    }

    /** @return false only when the doctor has switched "available for consultation" off */
    public boolean isAvailable(int doctorId) throws DataAccessException {
        return execute(con -> {
            try (PreparedStatement ps = con.prepareStatement(
                    "SELECT available FROM doctor_availability WHERE doctor_id = ?")) {
                ps.setInt(1, doctorId);
                try (ResultSet rs = ps.executeQuery()) {
                    return !rs.next() || rs.getBoolean(1);   // no row = available
                }
            }
        });
    }

    public void setAvailable(int doctorId, boolean available) throws DataAccessException {
        execute(con -> {
            try (PreparedStatement ps = con.prepareStatement(
                    "INSERT INTO doctor_availability (doctor_id, available) VALUES (?, ?) "
                            + "ON DUPLICATE KEY UPDATE available = VALUES(available)")) {
                ps.setInt(1, doctorId);
                ps.setBoolean(2, available);
                ps.executeUpdate();
            }
            return null;
        });
    }
}
