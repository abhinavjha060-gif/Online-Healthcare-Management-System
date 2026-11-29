package com.healthcare.database;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.attribute.PosixFilePermissions;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.util.Properties;

/**
 * Opens connections to the MySQL database.
 * <p>Each setting is looked up in this order (first hit wins):
 * <ol>
 *   <li>environment variable  DB_URL, DB_USER, DB_PASSWORD, DB_SSL_MODE</li>
 *   <li>JVM option            -Ddb.url=... -Ddb.user=... -Ddb.password=...</li>
 *   <li>the user file         ~/.medicare/db.properties   (written by the first-run dialog)</li>
 *   <li>a file                ./db.properties             (next to where the app is started)</li>
 *   <li>the bundled file      /db.properties on the classpath (placeholder password)</li>
 *   <li>built-in defaults     localhost, healthcare_db, root, empty password</li>
 * </ol>
 * Thread-safety: the loaded files live in a <code>volatile</code> {@link Properties} reference that
 * is only ever replaced as a whole ({@link #reload()}) and never modified afterwards, so any
 * thread sees either the complete old or the complete new configuration.
 */
public final class DatabaseConnection {

    public static final String DEFAULT_DB_NAME = "healthcare_db";

    private static final String DEFAULT_URL  = "jdbc:mysql://localhost:3306/" + DEFAULT_DB_NAME;
    private static final String DEFAULT_USER = "root";
    private static final String DEFAULT_SSL  = "PREFERRED";

    /** Replaced as a whole by reload(); never mutated after it is published. */
    private static volatile Properties fileConfig = loadFileConfig();

    private static volatile String lastError = null;
    private static volatile SQLException lastException = null;

    private DatabaseConnection() { }

    // ------------------------------------------------------------------
    // connections
    // ------------------------------------------------------------------

    /** @return an open connection to the application database, or null (see {@link #getLastError()}) */
    public static Connection getConnection() {
        try {
            Connection con = open(getUrl());
            lastError = null;
            lastException = null;
            return con;
        } catch (SQLException e) {
            lastError = e.getMessage();
            lastException = e;
            System.err.println("[DB] Could not connect: " + e.getMessage());
            return null;
        }
    }

    /** Opens a connection to any URL with the configured user and password. */
    public static Connection open(String url) throws SQLException {
        return DriverManager.getConnection(withSslMode(url), user(), password());
    }

    /** The configured URL without the database name, e.g. jdbc:mysql://localhost:3306/ */
    public static String serverUrl() {
        String url = stripQuery(getUrl());
        int schemeEnd = url.indexOf("//");
        int slash = schemeEnd < 0 ? -1 : url.indexOf('/', schemeEnd + 2);
        return slash < 0 ? url + "/" : url.substring(0, slash + 1);
    }

    /** Name of the database inside the configured URL (healthcare_db unless DB_URL says otherwise). */
    public static String databaseName() {
        String url = stripQuery(getUrl());
        int schemeEnd = url.indexOf("//");
        int slash = schemeEnd < 0 ? -1 : url.indexOf('/', schemeEnd + 2);
        String name = slash < 0 ? "" : url.substring(slash + 1);
        return name.isEmpty() ? DEFAULT_DB_NAME : name;
    }

    /** Checks that the MySQL SERVER accepts the configured user / password (the database may not exist yet). */
    public static void testServer() throws SQLException {
        open(serverUrl()).close();
    }

    /** Same check with credentials typed in the dialog (nothing is saved). */
    public static void testServer(String host, int port, String user, String password) throws SQLException {
        String url = withSslMode("jdbc:mysql://" + host + ":" + port + "/");
        DriverManager.getConnection(url, user, password).close();
    }

    /** Quick check used by tests and diagnostics. */
    public static boolean isAvailable() {
        try (Connection con = getConnection()) {
            return con != null;
        } catch (SQLException e) {
            return false;
        }
    }

    public static String getLastError() {
        return lastError;
    }

    public static SQLException getLastException() {
        return lastException;
    }

    /** The JDBC URL in use (never contains the password) - for messages. */
    public static String getUrl() {
        return setting("DB_URL", "db.url", DEFAULT_URL);
    }

    // ------------------------------------------------------------------
    // user configuration (~/.medicare/db.properties)
    // ------------------------------------------------------------------

    public static Path userConfigFile() {
        return Paths.get(System.getProperty("user.home"), ".medicare", "db.properties");
    }

    /** Saves the credentials typed in the first-run dialog and makes them active at once. */
    public static void saveUserConfig(String host, int port, String user, String password) throws IOException {
        Properties props = new Properties();
        props.setProperty("db.url", "jdbc:mysql://" + host + ":" + port + "/" + databaseName());
        props.setProperty("db.user", user);
        props.setProperty("db.password", password == null ? "" : password);

        Path file = userConfigFile();
        Files.createDirectories(file.getParent());
        try (OutputStream out = Files.newOutputStream(file)) {
            props.store(out, "MediCare database settings (created by the first-run dialog)");
        }
        try {
            Files.setPosixFilePermissions(file, PosixFilePermissions.fromString("rw-------"));
        } catch (UnsupportedOperationException | IOException ignored) {
            // Windows: the file is inside the user's own profile folder
        }
        reload();
    }

    /** Re-reads the property files (after the dialog saved new credentials). */
    public static void reload() {
        fileConfig = loadFileConfig();
    }

    // ------------------------------------------------------------------

    private static String user() {
        return setting("DB_USER", "db.user", DEFAULT_USER);
    }

    private static String password() {
        return setting("DB_PASSWORD", "db.password", "");
    }

    private static String sslMode() {
        return setting("DB_SSL_MODE", "db.sslMode", DEFAULT_SSL);
    }

    /** Adds sslMode=... to MySQL URLs that do not name one (encrypted connection when the server offers it). */
    private static String withSslMode(String url) {
        if (!url.startsWith("jdbc:mysql:") || url.contains("sslMode=")) {
            return url;
        }
        return url + (url.contains("?") ? "&" : "?") + "sslMode=" + sslMode();
    }

    private static String stripQuery(String url) {
        int q = url.indexOf('?');
        return q < 0 ? url : url.substring(0, q);
    }

    private static String setting(String envName, String propName, String fallback) {
        String value = System.getenv(envName);
        if (value == null || value.isEmpty()) {
            value = System.getProperty(propName);
        }
        if (value == null) {
            value = fileConfig.getProperty(propName);
        }
        return value == null ? fallback : value;
    }

    /** Later sources override earlier ones: bundled < ./db.properties < ~/.medicare/db.properties. */
    private static Properties loadFileConfig() {
        Properties props = new Properties();

        try (InputStream in = DatabaseConnection.class.getResourceAsStream("/db.properties")) {
            if (in != null) {
                props.load(in);
            }
        } catch (IOException e) {
            System.err.println("[DB] Could not read bundled db.properties: " + e.getMessage());
        }

        load(props, Paths.get("db.properties"));
        load(props, userConfigFile());
        return props;
    }

    private static void load(Properties props, Path file) {
        if (Files.isRegularFile(file)) {
            try (InputStream in = Files.newInputStream(file)) {
                props.load(in);
            } catch (IOException e) {
                System.err.println("[DB] Could not read " + file + ": " + e.getMessage());
            }
        }
    }
}
