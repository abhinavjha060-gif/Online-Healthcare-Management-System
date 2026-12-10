package com.healthcare.service;

import com.healthcare.dao.SettingsDAO;
import com.healthcare.exception.DataAccessException;

import javafx.application.Platform;

import java.util.Map;

public final class SettingsService {
    private static final SettingsDAO DAO = new SettingsDAO();
    private static Map<String, String> cache;

    private SettingsService() { }

    //loads the settings into the cache
    public static synchronized void preload() throws DataAccessException {
        cache = DAO.loadAll();
    }

    //returns the cached settings, or the defaults on the UI thread
    private static synchronized Map<String, String> settings() {
        if (cache == null) {
            if (Platform.isFxApplicationThread()) {
                return SettingsDAO.defaults();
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

    //clears the cache so the next read reloads
    public static synchronized void reload() {
        cache = null;
    }

    //saves the settings and clears the cache
    public static synchronized void save(Map<String, String> values) throws DataAccessException {
        DAO.saveAll(values);
        cache = null;
    }

    //returns one setting value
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
