package com.healthcare.model;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * Remembers WHO is logged in, so every screen can show the right name.
 * Set once at login, read by the dashboards and by background threads.
 * <p>Thread-safety: the only shared state is {@code currentUser}. It is <code>volatile</code>
 * because it is written on the FX thread (login / logout / idle timeout) and read from
 * pool threads (DAOs write the acting user into audit_log): volatile guarantees a reader never
 * sees a stale user after logout. The listener list is copy-on-write for the same reason.
 */
public class UserSession {

    private static volatile User currentUser;

    /** Run when the session ends (e.g. NotificationBell cancels its polling service). */
    private static final List<Runnable> LOGOUT_LISTENERS = new CopyOnWriteArrayList<>();

    private UserSession() { }

    public static void setCurrentUser(User user) {
        currentUser = user;
    }

    public static User getCurrentUser() {
        return currentUser;
    }

    public static boolean isLoggedIn() {
        return currentUser != null;
    }

    public static int getUserId() {
        User user = currentUser;
        return user == null ? -1 : user.getUserId();
    }

    public static String getFullName() {
        User user = currentUser;
        return user == null ? "Guest" : user.getFullName();
    }

    /** First word of the name, e.g. "Rahul" from "Rahul Sharma". */
    public static String getFirstName() {
        String[] parts = getFullName().trim().split("\\s+");
        return parts[0];
    }

    /** Initials for the avatar circle, e.g. "RS". Skips titles like "Dr.". */
    public static String getInitials() {
        StringBuilder sb = new StringBuilder();
        for (String part : getFullName().trim().split("\\s+")) {
            if (part.equalsIgnoreCase("Dr.") || part.equalsIgnoreCase("Dr")) {
                continue;
            }
            if (!part.isEmpty() && sb.length() < 2) {
                sb.append(Character.toUpperCase(part.charAt(0)));
            }
        }
        return sb.length() == 0 ? "?" : sb.toString();
    }

    public static void addLogoutListener(Runnable listener) {
        LOGOUT_LISTENERS.add(listener);
    }

    /** Ends the session and tells everybody who registered. */
    public static void clear() {
        currentUser = null;
        for (Runnable listener : LOGOUT_LISTENERS) {
            listener.run();
        }
    }
}
