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

public final class DatabaseInitializer {
    private static final String DEMO_PASSWORD = "password123";
    private static final String ADMIN_PASSWORD = "admin123";

    private DatabaseInitializer() { }

    //creates the database and demo data if needed
    public static synchronized void initialize() throws DataAccessException {
        initialize(new Pbkdf2PasswordHasher());
    }

    //same as above with the given password hasher
    public static synchronized void initialize(PasswordHasher hasher) throws DataAccessException {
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

    private static final List<String> TABLES = List.of(
            "users", "patients", "doctors", "doctor_schedules", "appointments", "medical_records",
            "feedback", "system_settings", "patient_health_info", "doctor_availability",
            "notification_reads", "audit_log", "password_reset_tokens");

    public static final String APP_USER = "medicare_app";

    //checks if all tables already exist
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
            return false;
        }
    }

    //creates the limited MySQL account and switches the app to it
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
                String rights = "SELECT, INSERT, UPDATE, DELETE";
                if (name.equals("audit_log")) {
                    rights = "SELECT, INSERT";
                } else if (parts[1].contains("VIEW")) {
                    rights = "SELECT";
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

    //returns the name of the database user in use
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

    //creates a random password
    private static String randomPassword() {
        String chars = "ABCDEFGHJKLMNPQRSTUVWXYZabcdefghijkmnpqrstuvwxyz23456789";
        java.security.SecureRandom random = new java.security.SecureRandom();
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < 28; i++) {
            sb.append(chars.charAt(random.nextInt(chars.length())));
        }
        return sb.toString();
    }

    //returns the host of a jdbc url
    private static String hostOf(String url) {
        String rest = url.substring(url.indexOf("//") + 2);
        String hostPort = rest.contains("/") ? rest.substring(0, rest.indexOf('/')) : rest;
        return hostPort.contains(":") ? hostPort.substring(0, hostPort.indexOf(':')) : hostPort;
    }

    //returns the port of a jdbc url
    private static int portOf(String url) {
        String rest = url.substring(url.indexOf("//") + 2);
        String hostPort = rest.contains("/") ? rest.substring(0, rest.indexOf('/')) : rest;
        return hostPort.contains(":") ? Integer.parseInt(hostPort.substring(hostPort.indexOf(':') + 1)) : 3306;
    }

    //creates the database if it does not exist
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

    //checks if the users table is empty
    private static boolean isEmpty(Connection con) throws SQLException {
        try (Statement st = con.createStatement();
             ResultSet rs = st.executeQuery("SELECT COUNT(*) FROM users")) {
            rs.next();
            return rs.getInt(1) == 0;
        }
    }

    //inserts the demo users, appointments and one encrypted record
    private static void seed(Connection con, PasswordHasher hasher) throws SQLException, DataAccessException {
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
                    ps.setInt(1, i + 1);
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

    //runs every statement of a sql resource
    private static void runScript(Connection con, String resource) throws SQLException {
        for (String sql : split(readResource(resource))) {
            try (Statement st = con.createStatement()) {
                st.execute(sql);
            }
        }
    }

    //reads a resource file as text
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

    //splits a sql script into statements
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
                inQuote = !inQuote;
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

    //adds a statement to the list if it is not empty
    private static void addIfNotBlank(List<String> list, StringBuilder sb) {
        String s = sb.toString().trim();
        if (!s.isEmpty()) {
            list.add(s);
        }
    }
}
