package com.healthcare.model;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

public class UserSession {
    private static volatile User currentUser;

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

    public static String getFirstName() {
        String[] parts = getFullName().trim().split("\\s+");
        return parts[0];
    }

    //returns the initials of the logged-in user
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

    //registers something to run at logout
    public static void addLogoutListener(Runnable listener) {
        LOGOUT_LISTENERS.add(listener);
    }

    //ends the session and runs the logout listeners
    public static void clear() {
        currentUser = null;
        for (Runnable listener : LOGOUT_LISTENERS) {
            listener.run();
        }
    }
}
