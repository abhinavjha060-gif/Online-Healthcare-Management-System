package com.healthcare.database;

import com.healthcare.dao.MedicalRecordDAO;
import com.healthcare.exception.DataAccessException;
import com.healthcare.security.PasswordHasher;
import com.healthcare.security.Pbkdf2PasswordHasher;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

/**
 * Creates and fills the database on the first run, so nobody has to run SQL by hand.
 * <ol>
 *   <li>CREATE DATABASE IF NOT EXISTS (needs a MySQL account that may create databases)</li>
 *   <li>schema.sql - every statement is IF NOT EXISTS / CREATE OR REPLACE, so it is safe on every start</li>
 *   <li>when the users table is empty: seed everything in ONE transaction - users with PBKDF2
 *       hashed passwords, seed.sql, and the demo medical record encrypted by MedicalRecordDAO</li>
 * </ol>
 */
public final class DatabaseInitializer {

    private static final String DEMO_PASSWORD = "password123";
    private static final String ADMIN_PASSWORD = "admin123";

    private DatabaseInitializer() { }

    /** Safe to call on every start; does nothing when everything exists. */
    public static synchronized void initialize() throws DataAccessException {
        initialize(new Pbkdf2PasswordHasher());
    }

    /** @param hasher injectable so tests can seed quickly */
    public static synchronized void initialize(PasswordHasher hasher) throws DataAccessException {

        // Fast path used on every normal start (also by the least-privilege account, which may
        // not CREATE anything): everything is there, nothing to do.
        if (isSchemaComplete()) {
            return;
        }

        try {
            createDatabase();
            try (Connection con = DatabaseConnection.open(DatabaseConnection.getUrl())) {
                runScript(con, "/schema.sql");
                if (isEmpty(con)) {
                    seed(con, hasher);
                }
            }
        } catch (SQLException e) {
            throw new DataAccessException("Database set-up failed: " + e.getMessage(), e);
        }
    }

    /** The tables schema.sql creates. */
    private static final List<String> TABLES = List.of(
            "users", "patients", "doctors", "doctor_schedules", "appointments", "medical_records",
            "feedback", "system_settings", "patient_health_info", "doctor_availability",
            "notification_reads", "audit_log", "password_reset_tokens");

    /** Name of the limited account created after the first run (see {@link #restrictAccount()}). */
    public static final String APP_USER = "medicare_app";

    private static boolean isSchemaComplete() {
        try (Connection con = DatabaseConnection.open(DatabaseConnection.getUrl());
             Statement st = con.createStatement();
             ResultSet rs = st.executeQuery("SELECT table_name FROM information_schema.tables "
                     + "WHERE table_schema = DATABASE()")) {
            java.util.Set<String> found = new java.util.HashSet<>();
            while (rs.next()) {
                found.add(rs.getString(1).toLowerCase());
            }
            return found.containsAll(TABLES);
        } catch (SQLException e) {
            return false;       // database missing or not reachable: the full set-up reports the real reason
        }
    }

    /**
     * Least privilege (checklist 5.12): after the first run the application stops using the
     * administrator account. A dedicated account that may only SELECT / INSERT / UPDATE / DELETE
     * in this one database (and only SELECT / INSERT on audit_log, so history cannot be rewritten)
     * is created with a random password, which is saved in ~/.medicare/db.properties.
     * Best effort: any problem is reported on stderr and the current account keeps working.
     *
     * @return true when the application now uses the limited account
     */
    public static synchronized boolean restrictAccount() {
        String host = hostOf(DatabaseConnection.getUrl());
        boolean local = host.equals("localhost") || host.equals("127.0.0.1");
        if (!local || APP_USER.equals(currentUser())) {
            return APP_USER.equals(currentUser());
        }

        String db = DatabaseConnection.databaseName();
        String password = randomPassword();

        try (Connection con = DatabaseConnection.open(DatabaseConnection.getUrl());
             Statement st = con.createStatement()) {

            List<String> tables = new ArrayList<>();
            try (ResultSet rs = st.executeQuery("SELECT table_name, table_type FROM information_schema.tables "
                    + "WHERE table_schema = DATABASE()")) {
                while (rs.next()) {
                    tables.add(rs.getString(1) + "|" + rs.getString(2));
                }
            }

            st.executeUpdate("CREATE USER IF NOT EXISTS '" + APP_USER + "'@'localhost' IDENTIFIED BY '" + password + "'");
            st.executeUpdate("ALTER USER '" + APP_USER + "'@'localhost' IDENTIFIED BY '" + password + "'");

            for (String entry : tables) {
                String[] parts = entry.split("\\|");
                String name = parts[0];
                String rights;
                if (parts[1].contains("VIEW") || name.equals("audit_log")) {
                    rights = name.equals("audit_log") ? "SELECT, INSERT" : "SELECT";
                } else {
                    rights = "SELECT, INSERT, UPDATE, DELETE";
                }
                st.executeUpdate("GRANT " + rights + " ON `" + db + "`.`" + name + "` TO '" + APP_USER + "'@'localhost'");
            }
            st.executeUpdate("FLUSH PRIVILEGES");

        } catch (SQLException e) {
            System.err.println("[DB] Could not create the limited account (keeping the current one): " + e.getMessage());
            return false;
        }

        try {
            int port = portOf(DatabaseConnection.getUrl());
            DatabaseConnection.saveUserConfig(host, port, APP_USER, password);
            return true;
        } catch (IOException e) {
            System.err.println("[DB] Could not save the limited account: " + e.getMessage());
            return false;
        }
    }

    private static String currentUser() {
        String env = System.getenv("DB_USER");
        if (env != null && !env.isEmpty()) {
            return env;
        }
        String prop = System.getProperty("db.user");
        if (prop != null) {
            return prop;
        }
        try (Connection con = DatabaseConnection.getConnection()) {
            if (con == null) {
                return "";
            }
            String u = con.getMetaData().getUserName();
            return u == null ? "" : u.replaceAll("@.*", "");
        } catch (SQLException e) {
            return "";
        }
    }

    private static String randomPassword() {
        String chars = "ABCDEFGHJKLMNPQRSTUVWXYZabcdefghijkmnpqrstuvwxyz23456789";
        java.security.SecureRandom random = new java.security.SecureRandom();
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < 28; i++) {
            sb.append(chars.charAt(random.nextInt(chars.length())));
        }
        return sb.toString();
    }

    private static String hostOf(String url) {
        String rest = url.substring(url.indexOf("//") + 2);
        String hostPort = rest.contains("/") ? rest.substring(0, rest.indexOf('/')) : rest;
        return hostPort.contains(":") ? hostPort.substring(0, hostPort.indexOf(':')) : hostPort;
    }

    private static int portOf(String url) {
        String rest = url.substring(url.indexOf("//") + 2);
        String hostPort = rest.contains("/") ? rest.substring(0, rest.indexOf('/')) : rest;
        return hostPort.contains(":") ? Integer.parseInt(hostPort.substring(hostPort.indexOf(':') + 1)) : 3306;
    }

    private static void createDatabase() throws SQLException {
        String name = DatabaseConnection.databaseName();
        if (!name.matches("[A-Za-z0-9_]+")) {
            throw new SQLException("Unsafe database name: " + name);
        }
        try (Connection con = DatabaseConnection.open(DatabaseConnection.serverUrl());
             Statement st = con.createStatement()) {
            st.executeUpdate("CREATE DATABASE IF NOT EXISTS `" + name
                    + "` CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci");
        }
    }

    private static boolean isEmpty(Connection con) throws SQLException {
        try (Statement st = con.createStatement();
             ResultSet rs = st.executeQuery("SELECT COUNT(*) FROM users")) {
            rs.next();
            return rs.getInt(1) == 0;
        }
    }

    private static void seed(Connection con, PasswordHasher hasher) throws SQLException, DataAccessException {

        // hash first (slow on purpose) so the transaction itself stays short
        String[][] users = {
                {"System Admin",     "admin@healthcare.com",        "9000000000", "Admin",   ADMIN_PASSWORD},
                {"Dr. Anil Verma",   "anil.verma@healthcare.com",   "9000000001", "Doctor",  DEMO_PASSWORD},
                {"Dr. Sneha Sharma", "sneha.sharma@healthcare.com", "9000000002", "Doctor",  DEMO_PASSWORD},
                {"Dr. Rohan Mehta",  "rohan.mehta@healthcare.com",  "9000000003", "Doctor",  DEMO_PASSWORD},
                {"Rahul Sharma",     "rahul@gmail.com",             "9876543210", "Patient", DEMO_PASSWORD},
                {"Priya Singh",      "priya@gmail.com",             "9876543211", "Patient", DEMO_PASSWORD},
                {"Aman Kumar",       "aman@gmail.com",              "9876543212", "Patient", DEMO_PASSWORD},
        };
        String[] hashes = new String[users.length];
        for (int i = 0; i < users.length; i++) {
            hashes[i] = hasher.hash(users[i][4]);
        }

        boolean oldAutoCommit = con.getAutoCommit();
        con.setAutoCommit(false);
        try {
            try (PreparedStatement ps = con.prepareStatement(
                    "INSERT INTO users (user_id, full_name, email, password_hash, phone, role) "
                            + "VALUES (?, ?, ?, ?, ?, ?)")) {
                for (int i = 0; i < users.length; i++) {
                    ps.setInt(1, i + 1);               // fixed ids: seed.sql refers to them
                    ps.setString(2, users[i][0]);
                    ps.setString(3, users[i][1]);
                    ps.setString(4, hashes[i]);
                    ps.setString(5, users[i][2]);
                    ps.setString(6, users[i][3]);
                    ps.addBatch();
                }
                ps.executeBatch();
            }

            runScript(con, "/seed.sql");

            // demo record of appointment 1: written through the DAO so it is encrypted
            new MedicalRecordDAO().insertRecord(con, 5, 2, 1, "Viral fever",
                    "Paracetamol 500mg - twice a day for 3 days", "Rest and plenty of fluids",
                    LocalDate.now().minusDays(14));

            con.commit();
        } catch (SQLException | DataAccessException | RuntimeException e) {
            con.rollback();
            throw e;
        } finally {
            con.setAutoCommit(oldAutoCommit);
        }
    }

    // ------------------------------------------------------------------
    // tiny SQL script runner (no DELIMITER support needed any more)
    // ------------------------------------------------------------------

    private static void runScript(Connection con, String resource) throws SQLException {
        for (String sql : split(readResource(resource))) {
            try (Statement st = con.createStatement()) {
                st.execute(sql);
            }
        }
    }

    private static String readResource(String name) throws SQLException {
        try (InputStream in = DatabaseInitializer.class.getResourceAsStream(name)) {
            if (in == null) {
                throw new SQLException("Missing resource " + name);
            }
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new SQLException("Cannot read " + name + ": " + e.getMessage(), e);
        }
    }

    /** Splits on ';' outside quotes, dropping -- comments. */
    static List<String> split(String script) {
        List<String> statements = new ArrayList<>();
        StringBuilder current = new StringBuilder();
        boolean inQuote = false;

        for (int i = 0; i < script.length(); i++) {
            char c = script.charAt(i);

            if (!inQuote && c == '-' && i + 1 < script.length() && script.charAt(i + 1) == '-') {
                while (i < script.length() && script.charAt(i) != '\n') {
                    i++;
                }
                current.append('\n');
                continue;
            }
            if (c == '\'') {
                inQuote = !inQuote;           // '' inside a string toggles twice: stays correct
            }
            if (c == ';' && !inQuote) {
                addIfNotBlank(statements, current);
                current.setLength(0);
            } else {
                current.append(c);
            }
        }
        addIfNotBlank(statements, current);
        return statements;
    }

    private static void addIfNotBlank(List<String> list, StringBuilder sb) {
        String s = sb.toString().trim();
        if (!s.isEmpty()) {
            list.add(s);
        }
    }
}
