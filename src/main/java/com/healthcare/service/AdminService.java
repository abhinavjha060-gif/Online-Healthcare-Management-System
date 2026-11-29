package com.healthcare.service;

import com.healthcare.dao.AdminAppointmentDAO;
import com.healthcare.dao.AnalyticsDAO;
import com.healthcare.dao.AuditDAO;
import com.healthcare.dao.DoctorDAO;
import com.healthcare.dao.UserAdminDAO;
import com.healthcare.exception.AccessDeniedException;
import com.healthcare.exception.DataAccessException;
import com.healthcare.model.AppointmentRow;
import com.healthcare.model.DoctorInfo;
import com.healthcare.model.Permission;
import com.healthcare.model.User;
import com.healthcare.security.PasswordHasher;
import com.healthcare.security.Pbkdf2PasswordHasher;

import java.security.SecureRandom;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.Map;

/** Administration: users, appointments, analytics and reset codes. Admins never touch clinical content. */
public class AdminService {

    /** Result of creating a user, including the one-time temporary password. */
    public static class CreatedUser {
        public final UserAdminDAO.Result result;
        public final String temporaryPassword;      // null unless result == OK

        CreatedUser(UserAdminDAO.Result result, String temporaryPassword) {
            this.result = result;
            this.temporaryPassword = temporaryPassword;
        }
    }

    private static final String ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZabcdefghijkmnpqrstuvwxyz23456789";
    private static final SecureRandom RANDOM = new SecureRandom();

    private final UserAdminDAO users = new UserAdminDAO();
    private final AdminAppointmentDAO appointments = new AdminAppointmentDAO();
    private final AnalyticsDAO analytics = new AnalyticsDAO();
    private final DoctorDAO doctors = new DoctorDAO();
    private final ResetService resets;
    private final PasswordHasher hasher;

    public AdminService() {
        this(new Pbkdf2PasswordHasher());
    }

    public AdminService(PasswordHasher hasher) {
        this.hasher = hasher;
        this.resets = new ResetService(hasher);
    }

    // ---------------------------------------------------------------- users

    public List<UserAdminDAO.UserRow> allUsers() throws DataAccessException {
        return users.findAll();
    }

    /** Creates the user with a random temporary password that must be changed at the first login. */
    public CreatedUser addUser(User admin, String name, String email, String role, String specialization)
            throws AccessDeniedException, DataAccessException {
        require(admin, Permission.MANAGE_USERS);
        String temporary = randomPassword(12);
        UserAdminDAO.Result result = users.addUser(name, email, role, specialization, hasher.hash(temporary));
        new AuditDAO().logQuietly(admin, AuditDAO.USER_ADMIN, "user", email, "created as " + role, true);
        return new CreatedUser(result, result == UserAdminDAO.Result.OK ? temporary : null);
    }

    public UserAdminDAO.Result updateUser(int userId, String name, String email) throws DataAccessException {
        return users.updateUser(userId, name, email);
    }

    public boolean setStatus(int userId, String status) throws DataAccessException {
        return users.setStatus(userId, status);
    }

    public boolean deleteUser(int userId) throws DataAccessException {
        return users.delete(userId);
    }

    /** Generates a password reset code for a user (the admin tells it to the user). */
    public String generateResetCode(User admin, int userId) throws AccessDeniedException, DataAccessException {
        return resets.issueCode(admin, userId);
    }

    // --------------------------------------------------------- appointments

    public List<AppointmentRow> allAppointments() throws DataAccessException {
        return appointments.findAll();
    }

    public List<AdminAppointmentDAO.PatientItem> patients() throws DataAccessException {
        return appointments.getPatients();
    }

    public List<DoctorInfo> doctors() throws DataAccessException {
        return doctors.findAll();
    }

    public String schedule(int patientId, int doctorId, LocalDate date, LocalTime time, String reason)
            throws DataAccessException {
        return appointments.schedule(patientId, doctorId, date, time, reason);
    }

    public String reschedule(int appointmentId, LocalDate date, LocalTime time) throws DataAccessException {
        return appointments.reschedule(appointmentId, date, time);
    }

    public boolean confirm(int appointmentId) throws DataAccessException {
        return appointments.confirm(appointmentId);
    }

    public boolean cancel(int appointmentId) throws DataAccessException {
        return appointments.cancel(appointmentId);
    }

    public boolean deleteAppointment(int appointmentId) throws DataAccessException {
        return appointments.delete(appointmentId);
    }

    /** Free slots for the admin's schedule form (same rules as patient booking). */
    public List<LocalTime> freeSlots(int doctorId, LocalDate date, int slotMinutes) throws DataAccessException {
        return new com.healthcare.dao.AppointmentDAO().getAvailableSlots(doctorId, date, slotMinutes);
    }

    // ------------------------------------------------------------ analytics

    public int[] dashboardCounts() throws DataAccessException {
        return analytics.getDashboardCounts();
    }

    public int[] totals() throws DataAccessException {
        return analytics.getTotals();
    }

    public Map<com.healthcare.model.AppointmentStatus, Integer> statusCounts() throws DataAccessException {
        return analytics.getStatusCounts();
    }

    public List<AnalyticsDAO.DoctorStat> doctorStats() throws DataAccessException {
        return analytics.getDoctorStats();
    }

    // -------------------------------------------------------------- helpers

    private static void require(User admin, Permission permission) throws AccessDeniedException {
        if (admin == null || !admin.can(permission)) {
            new AuditDAO().logQuietly(admin, AuditDAO.ACCESS_DENIED, "admin", null, permission.name(), false);
            throw new AccessDeniedException("You are not allowed to do this.");
        }
    }

    static String randomPassword(int length) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < length - 2; i++) {
            sb.append(ALPHABET.charAt(RANDOM.nextInt(ALPHABET.length())));
        }
        // the password rules need a letter and a digit
        sb.append("aA".charAt(RANDOM.nextInt(2)));
        sb.append((char) ('2' + RANDOM.nextInt(8)));
        return sb.toString();
    }
}
