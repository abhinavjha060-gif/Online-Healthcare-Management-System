package com.healthcare;

import com.healthcare.database.DatabaseConnection;
import com.healthcare.database.DatabaseInitializer;
import com.healthcare.model.User;
import com.healthcare.model.UserFactory;
import com.healthcare.security.PasswordHasher;
import com.healthcare.security.Pbkdf2PasswordHasher;
import org.junit.jupiter.api.BeforeAll;

import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;

import static org.junit.jupiter.api.Assumptions.assumeTrue;

/**
 * Base class of the tests that need MySQL. They run only when DB_URL points at a database whose
 * name ends with "_test" (for example jdbc:mysql://localhost:3306/healthcare_test), because the
 * database is dropped and re-created once per test run. Otherwise they are skipped, so
 * "mvn test" is also green on a machine without MySQL.
 *
 * Demo ids created by the initializer: 1 admin, 2-4 doctors, 5-7 patients.
 */
public abstract class DbTestBase {

    /** Few iterations: the tests are about behaviour, not about the cost of PBKDF2. */
    protected static final PasswordHasher FAST_HASHER = new Pbkdf2PasswordHasher(1_000);

    private static boolean prepared = false;

    protected static final User ADMIN     = UserFactory.fromRow(1, "System Admin", "admin@healthcare.com", "Admin");
    protected static final User DOCTOR_2  = UserFactory.fromRow(2, "Dr. Anil Verma", "anil.verma@healthcare.com", "Doctor");
    protected static final User DOCTOR_3  = UserFactory.fromRow(3, "Dr. Sneha Sharma", "sneha.sharma@healthcare.com", "Doctor");
    protected static final User DOCTOR_4  = UserFactory.fromRow(4, "Dr. Rohan Mehta", "rohan.mehta@healthcare.com", "Doctor");
    protected static final User PATIENT_5 = UserFactory.fromRow(5, "Rahul Sharma", "rahul@gmail.com", "Patient");
    protected static final User PATIENT_6 = UserFactory.fromRow(6, "Priya Singh", "priya@gmail.com", "Patient");
    protected static final User PATIENT_7 = UserFactory.fromRow(7, "Aman Kumar", "aman@gmail.com", "Patient");

    @BeforeAll
    static synchronized void prepareDatabase() throws Exception {
        if (prepared) {
            return;
        }
        String name = DatabaseConnection.databaseName();
        assumeTrue(name.endsWith("_test"),
                "DB tests skipped: set DB_URL to a database whose name ends with _test (now: " + name + ")");

        try {
            DatabaseConnection.testServer();
        } catch (SQLException e) {
            assumeTrue(false, "DB tests skipped: MySQL is not reachable (" + e.getMessage() + ")");
        }

        try (Connection con = DatabaseConnection.open(DatabaseConnection.serverUrl());
             Statement st = con.createStatement()) {
            st.executeUpdate("DROP DATABASE IF EXISTS `" + name + "`");
        }
        DatabaseInitializer.initialize(FAST_HASHER);
        prepared = true;
    }

    protected static void exec(String sql) throws SQLException {
        try (Connection con = DatabaseConnection.getConnection(); Statement st = con.createStatement()) {
            st.executeUpdate(sql);
        }
    }

    protected static String queryString(String sql) throws SQLException {
        try (Connection con = DatabaseConnection.getConnection();
             Statement st = con.createStatement();
             ResultSet rs = st.executeQuery(sql)) {
            return rs.next() ? rs.getString(1) : null;
        }
    }

    protected static int queryInt(String sql) throws SQLException {
        String value = queryString(sql);
        return value == null ? 0 : Integer.parseInt(value);
    }

    protected static int auditCount(String action, int userId) throws SQLException {
        return queryInt("SELECT COUNT(*) FROM audit_log WHERE action = '" + action + "' AND user_id = " + userId);
    }
}
