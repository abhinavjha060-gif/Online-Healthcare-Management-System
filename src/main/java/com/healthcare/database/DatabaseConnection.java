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

public final class DatabaseConnection {
    public static final String DEFAULT_DB_NAME = "healthcare_db";

    private static final String DEFAULT_URL  = "jdbc:mysql://localhost:3306/" + DEFAULT_DB_NAME;
    private static final String DEFAULT_USER = "root";
    private static final String DEFAULT_SSL  = "PREFERRED";

    private static volatile Properties fileConfig = loadFileConfig();

    private static volatile String lastError = null;
    private static volatile SQLException lastException = null;

    private DatabaseConnection() { }

    //opens a connection to the application database, null on failure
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

    //opens a connection to the given url
    public static Connection open(String url) throws SQLException {
        return DriverManager.getConnection(withSslMode(url), user(), password());
    }

    //returns the server url without the database name
    public static String serverUrl() {
        String url = stripQuery(getUrl());
        int schemeEnd = url.indexOf("//");
        int slash = schemeEnd < 0 ? -1 : url.indexOf('/', schemeEnd + 2);
        return slash < 0 ? url + "/" : url.substring(0, slash + 1);
    }

    //returns the database name from the url
    public static String databaseName() {
        String url = stripQuery(getUrl());
        int schemeEnd = url.indexOf("//");
        int slash = schemeEnd < 0 ? -1 : url.indexOf('/', schemeEnd + 2);
        String name = slash < 0 ? "" : url.substring(slash + 1);
        return name.isEmpty() ? DEFAULT_DB_NAME : name;
    }

    //checks that the MySQL server accepts the configured login
    public static void testServer() throws SQLException {
        open(serverUrl()).close();
    }

    //checks that the server accepts the given login
    public static void testServer(String host, int port, String user, String password) throws SQLException {
        String url = withSslMode("jdbc:mysql://" + host + ":" + port + "/");
        DriverManager.getConnection(url, user, password).close();
    }

    //checks if the database can be reached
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

    public static String getUrl() {
        return setting("DB_URL", "db.url", DEFAULT_URL);
    }

    //returns the user's settings file
    public static Path userConfigFile() {
        return Paths.get(System.getProperty("user.home"), ".medicare", "db.properties");
    }

    //saves the login details typed in the dialog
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
        }
        reload();
    }

    //reads the settings files again
    public static void reload() {
        fileConfig = loadFileConfig();
    }

    //returns the configured database user
    private static String user() {
        return setting("DB_USER", "db.user", DEFAULT_USER);
    }

    //returns the configured database password
    private static String password() {
        return setting("DB_PASSWORD", "db.password", "");
    }

    //returns the configured ssl mode
    private static String sslMode() {
        return setting("DB_SSL_MODE", "db.sslMode", DEFAULT_SSL);
    }

    //adds the ssl mode to the url
    private static String withSslMode(String url) {
        if (!url.startsWith("jdbc:mysql:") || url.contains("sslMode=")) {
            return url;
        }
        return url + (url.contains("?") ? "&" : "?") + "sslMode=" + sslMode();
    }

    //removes the query part from a url
    private static String stripQuery(String url) {
        int q = url.indexOf('?');
        return q < 0 ? url : url.substring(0, q);
    }

    //reads a setting from environment, jvm option, file or default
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

    //loads the settings files, later ones override earlier ones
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

    //loads one settings file if it exists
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
