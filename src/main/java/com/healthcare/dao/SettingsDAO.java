package com.healthcare.dao;

import com.healthcare.exception.DataAccessException;

import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.util.LinkedHashMap;
import java.util.Map;

public class SettingsDAO extends BaseDAO {
    public static final String SYSTEM_NAME          = "system_name";
    public static final String SUPPORT_EMAIL        = "support_email";
    public static final String TIMEZONE             = "timezone";
    public static final String BOOKING_ENABLED      = "booking_enabled";
    public static final String CANCELLATION_ENABLED = "cancellation_enabled";
    public static final String SLOT_DURATION        = "slot_duration";
    public static final String APPOINTMENT_ALERTS   = "appointment_alerts";

    //returns the default settings
    public static Map<String, String> defaults() {
        Map<String, String> d = new LinkedHashMap<>();
        d.put(SYSTEM_NAME, "Online Healthcare Management System");
        d.put(SUPPORT_EMAIL, "support@healthcare.com");
        d.put(TIMEZONE, "India Standard Time (IST)");
        d.put(BOOKING_ENABLED, "true");
        d.put(CANCELLATION_ENABLED, "true");
        d.put(SLOT_DURATION, "30 minutes");
        d.put(APPOINTMENT_ALERTS, "true");
        return d;
    }

    //loads all settings
    public Map<String, String> loadAll() throws DataAccessException {
        return execute(con -> {
            Map<String, String> result = defaults();
            try (PreparedStatement ps = con.prepareStatement("SELECT setting_key, setting_value FROM system_settings");
                 ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    result.put(rs.getString(1), rs.getString(2));
                }
            }
            return result;
        });
    }

    //saves all given settings
    public void saveAll(Map<String, String> values) throws DataAccessException {
        String sql = "INSERT INTO system_settings (setting_key, setting_value) VALUES (?, ?) "
                + "ON DUPLICATE KEY UPDATE setting_value = VALUES(setting_value)";
        inTransaction(con -> {
            try (PreparedStatement ps = con.prepareStatement(sql)) {
                for (Map.Entry<String, String> e : values.entrySet()) {
                    ps.setString(1, e.getKey());
                    ps.setString(2, e.getValue());
                    ps.addBatch();
                }
                ps.executeBatch();
            }
            return null;
        });
    }
}
