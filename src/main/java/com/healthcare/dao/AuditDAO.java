package com.healthcare.dao;

import com.healthcare.exception.DataAccessException;
import com.healthcare.model.User;
import com.healthcare.model.UserSession;

import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;

/**
 * Append-only history in the audit_log table: who did what, when, and whether it worked.
 * Clinical CONTENT is never written here - only ids and short labels.
 */
public class AuditDAO extends BaseDAO {

    public static final String LOGIN_SUCCESS       = "LOGIN_SUCCESS";
    public static final String LOGIN_FAILURE       = "LOGIN_FAILURE";
    public static final String RECORD_READ         = "RECORD_READ";
    public static final String RECORD_WRITE        = "RECORD_WRITE";
    public static final String PASSWORD_CHANGE     = "PASSWORD_CHANGE";
    public static final String PASSWORD_RESET      = "PASSWORD_RESET";
    public static final String RESET_CODE_ISSUED   = "RESET_CODE_ISSUED";
    public static final String APPOINTMENT_STATUS  = "APPOINTMENT_STATUS";
    public static final String ACCESS_DENIED       = "ACCESS_DENIED";
    public static final String USER_ADMIN          = "USER_ADMIN";

    /** One line of the log (used by tests and by an admin report). */
    public static class Entry {
        public final Integer userId;
        public final String action;
        public final String entity;
        public final String entityId;
        public final String details;
        public final boolean success;

        Entry(Integer userId, String action, String entity, String entityId, String details, boolean success) {
            this.userId = userId;
            this.action = action;
            this.entity = entity;
            this.entityId = entityId;
            this.details = details;
            this.success = success;
        }
    }

    public void log(Integer userId, String email, String action, String entity,
                    String entityId, String details, boolean success) throws DataAccessException {

        execute(con -> {
            try (PreparedStatement ps = con.prepareStatement(
                    "INSERT INTO audit_log (user_id, user_email, action, entity, entity_id, details, success) "
                            + "VALUES (?, ?, ?, ?, ?, ?, ?)")) {
                if (userId == null || userId < 0) {
                    ps.setNull(1, java.sql.Types.INTEGER);
                } else {
                    ps.setInt(1, userId);
                }
                ps.setString(2, cut(email, 120));
                ps.setString(3, action);
                ps.setString(4, cut(entity, 40));
                ps.setString(5, cut(entityId, 40));
                ps.setString(6, cut(details, 255));
                ps.setBoolean(7, success);
                ps.executeUpdate();
            }
            return null;
        });
    }

    /** Logs for a known acting user. */
    public void log(User actor, String action, String entity, String entityId,
                    String details, boolean success) throws DataAccessException {
        log(actor == null ? null : actor.getUserId(), actor == null ? null : actor.getEmail(),
                action, entity, entityId, details, success);
    }

    /** Logs for whoever is logged in right now (admin screens that carry no user parameter). */
    public void logCurrent(String action, String entity, String entityId,
                           String details, boolean success) throws DataAccessException {
        log(UserSession.getCurrentUser(), action, entity, entityId, details, success);
    }

    /** Never throws: a failing audit write must not break the action (or hide an access-denied error). */
    public void logQuietly(User actor, String action, String entity, String entityId,
                           String details, boolean success) {
        try {
            log(actor, action, entity, entityId, details, success);
        } catch (DataAccessException e) {
            System.err.println("[Audit] could not write " + action + ": " + e.getMessage());
        }
    }

    public void logCurrentQuietly(String action, String entity, String entityId, String details) {
        logQuietly(UserSession.getCurrentUser(), action, entity, entityId, details, true);
    }

    /** Newest entries first. */
    public List<Entry> recent(int limit) throws DataAccessException {
        return execute(con -> {
            List<Entry> list = new ArrayList<>();
            try (Statement st = con.createStatement();
                 ResultSet rs = st.executeQuery("SELECT user_id, action, entity, entity_id, details, success "
                         + "FROM audit_log ORDER BY audit_id DESC LIMIT " + Math.max(1, limit))) {
                while (rs.next()) {
                    int uid = rs.getInt(1);
                    list.add(new Entry(rs.wasNull() ? null : uid, rs.getString(2), rs.getString(3),
                            rs.getString(4), rs.getString(5), rs.getBoolean(6)));
                }
            }
            return list;
        });
    }

    /** Number of entries with this action (and, when given, this user). */
    public int count(String action, Integer userId) throws DataAccessException {
        return execute(con -> {
            String sql = "SELECT COUNT(*) FROM audit_log WHERE action = ?"
                    + (userId == null ? "" : " AND user_id = ?");
            try (PreparedStatement ps = con.prepareStatement(sql)) {
                ps.setString(1, action);
                if (userId != null) {
                    ps.setInt(2, userId);
                }
                try (ResultSet rs = ps.executeQuery()) {
                    rs.next();
                    return rs.getInt(1);
                }
            }
        });
    }

    private static String cut(String s, int max) {
        return s == null ? null : (s.length() <= max ? s : s.substring(0, max));
    }
}
