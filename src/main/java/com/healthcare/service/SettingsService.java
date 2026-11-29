package com.healthcare.service;

import com.healthcare.dao.SettingsDAO;
import com.healthcare.exception.DataAccessException;

import javafx.application.Platform;

import java.util.Map;

/**
 * System settings, cached in memory.
 * <p>Thread-safety (why it is written this way):
 * <ul>
 *   <li>{@code cache} is only read or replaced inside <code>synchronized</code> methods, so two
 *       threads (UI thread and pool threads) never see a half-built map; the map is never
 *       modified after it is stored, only replaced as a whole.</li>
 *   <li>{@code get()} must never block the UI: on the FX thread it returns the cached values or
 *       the defaults and never opens a connection. The first real load happens in
 *       {@link #preload()} (called on a background thread after login).</li>
 * </ul>
 */
public final class SettingsService {

    private static final SettingsDAO DAO = new SettingsDAO();
    private static Map<String, String> cache;        // guarded by "this class" lock

    private SettingsService() { }

    /** Loads the table now (call from a background thread). */
    public static synchronized void preload() throws DataAccessException {
        cache = DAO.loadAll();
    }

    private static synchronized Map<String, String> settings() {
        if (cache == null) {
            if (Platform.isFxApplicationThread()) {
                return SettingsDAO.defaults();          // never hit the database on the UI thread
            }
            try {
                cache = DAO.loadAll();
            } catch (DataAccessException e) {
                System.err.println("[Settings] using defaults: " + e.getMessage());
                return SettingsDAO.defaults();
            }
        }
        return cache;
    }

    /** Re-reads the table on the next access. */
    public static synchronized void reload() {
        cache = null;
    }

    public static synchronized void save(Map<String, String> values) throws DataAccessException {
        DAO.saveAll(values);
        cache = null;
    }

    public static String get(String key) {
        return settings().getOrDefault(key, SettingsDAO.defaults().get(key));
    }

    public static boolean isEnabled(String key) {
        return "true".equalsIgnoreCase(get(key));
    }

    public static boolean isBookingEnabled()      { return isEnabled(SettingsDAO.BOOKING_ENABLED); }
    public static boolean isCancellationEnabled() { return isEnabled(SettingsDAO.CANCELLATION_ENABLED); }
    public static String  getSlotDuration()       { return get(SettingsDAO.SLOT_DURATION); }
}
