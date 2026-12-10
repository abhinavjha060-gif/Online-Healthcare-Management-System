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
import com.healthcare.model.UserSession;
import com.healthcare.security.PasswordHasher;
import com.healthcare.security.Pbkdf2PasswordHasher;

import java.security.SecureRandom;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.Map;

public class AdminService {
    public static class CreatedUser {
        public final UserAdminDAO.Result result;
        public final String temporaryPassword;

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

    //returns all users
    public List<UserAdminDAO.UserRow> allUsers() throws DataAccessException {
        return users.findAll();
    }

    //adds a user with a random temporary password
    public CreatedUser addUser(User admin, String name, String email, String role, String specialization)
            throws AccessDeniedException, DataAccessException {
        require(admin, Permission.MANAGE_USERS);
        String temporary = randomPassword(12);
        UserAdminDAO.Result result = users.addUser(name, email, role, specialization, hasher.hash(temporary));
        new AuditDAO().logQuietly(admin, AuditDAO.USER_ADMIN, "user", email, "created as " + role, true);
        return new CreatedUser(result, result == UserAdminDAO.Result.OK ? temporary : null);
    }

    //changes the name and email of a user
    public UserAdminDAO.Result updateUser(int userId, String name, String email)
            throws AccessDeniedException, DataAccessException {
        require(UserSession.getCurrentUser(), Permission.MANAGE_USERS);
        UserAdminDAO.Result result = users.updateUser(userId, name, email);
        if (result == UserAdminDAO.Result.OK) {
            new AuditDAO().logCurrentQuietly(AuditDAO.USER_ADMIN, "user", String.valueOf(userId),
                    "name/email edited");
        }
        return result;
    }

    //activates or deactivates a user
    public boolean setStatus(int userId, String status) throws AccessDeniedException, DataAccessException {
        require(UserSession.getCurrentUser(), Permission.MANAGE_USERS);
        boolean changed = users.setStatus(userId, status);
        if (changed) {
            new AuditDAO().logCurrentQuietly(AuditDAO.USER_ADMIN, "user", String.valueOf(userId),
                    "status set to " + status);
        }
        return changed;
    }

    //deletes a user; refused when it would destroy medical records (deactivate instead)
    public boolean deleteUser(int userId) throws AccessDeniedException, DataAccessException {
        require(UserSession.getCurrentUser(), Permission.MANAGE_USERS);
        if (users.hasClinicalRecords(userId)) {
            new AuditDAO().logQuietly(UserSession.getCurrentUser(), AuditDAO.USER_ADMIN, "user",
                    String.valueOf(userId), "delete refused: user has medical records", false);
            throw new DataAccessException("This user has medical records and deleting would destroy them. "
                    + "Use Activate / Deactivate to block the login instead.");
        }
        String who = users.findById(userId)
                .map(u -> u.email + " (" + u.role + ")")
                .orElse("user " + userId);
        boolean deleted = users.delete(userId);
        if (deleted) {
            new AuditDAO().logCurrentQuietly(AuditDAO.USER_ADMIN, "user", String.valueOf(userId),
                    "deleted " + who);
        }
        return deleted;
    }

    //creates a password reset code for a user
    public String generateResetCode(User admin, int userId) throws AccessDeniedException, DataAccessException {
        return resets.issueCode(admin, userId);
    }

    //returns all appointments
    public List<AppointmentRow> allAppointments() throws DataAccessException {
        return appointments.findAll();
    }

    //returns the active patients
    public List<AdminAppointmentDAO.PatientItem> patients() throws DataAccessException {
        return appointments.getPatients();
    }

    //returns the doctors
    public List<DoctorInfo> doctors() throws DataAccessException {
        return doctors.findAll();
    }

    //schedules an appointment for a patient
    public String schedule(int patientId, int doctorId, LocalDate date, LocalTime time, String reason)
            throws DataAccessException {
        return appointments.schedule(patientId, doctorId, date, time, reason);
    }

    //moves an appointment to a new date and time
    public String reschedule(int appointmentId, LocalDate date, LocalTime time) throws DataAccessException {
        return appointments.reschedule(appointmentId, date, time);
    }

    //confirms an appointment
    public boolean confirm(int appointmentId) throws DataAccessException {
        return appointments.confirm(appointmentId);
    }

    //cancels an appointment
    public boolean cancel(int appointmentId) throws DataAccessException {
        return appointments.cancel(appointmentId);
    }

    //deletes an appointment
    public boolean deleteAppointment(int appointmentId) throws DataAccessException {
        return appointments.delete(appointmentId);
    }

    //returns the free slots of a doctor on one date
    public List<LocalTime> freeSlots(int doctorId, LocalDate date, int slotMinutes) throws DataAccessException {
        return new com.healthcare.dao.AppointmentDAO().getAvailableSlots(doctorId, date, slotMinutes);
    }

    //returns the numbers for the dashboard cards
    public int[] dashboardCounts() throws DataAccessException {
        return analytics.getDashboardCounts();
    }

    //returns the analytics totals
    public int[] totals() throws DataAccessException {
        return analytics.getTotals();
    }

    //returns the appointment counts per status
    public Map<com.healthcare.model.AppointmentStatus, Integer> statusCounts() throws DataAccessException {
        return analytics.getStatusCounts();
    }

    //returns the statistics per doctor
    public List<AnalyticsDAO.DoctorStat> doctorStats() throws DataAccessException {
        return analytics.getDoctorStats();
    }

    //throws if the admin does not have the permission
    private static void require(User admin, Permission permission) throws AccessDeniedException {
        if (admin == null || !admin.can(permission)) {
            new AuditDAO().logQuietly(admin, AuditDAO.ACCESS_DENIED, "admin", null, permission.name(), false);
            throw new AccessDeniedException("You are not allowed to do this.");
        }
    }

    //creates a random password that follows the rules
    static String randomPassword(int length) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < length - 2; i++) {
            sb.append(ALPHABET.charAt(RANDOM.nextInt(ALPHABET.length())));
        }

        sb.append("aA".charAt(RANDOM.nextInt(2)));
        sb.append((char) ('2' + RANDOM.nextInt(8)));
        return sb.toString();
    }
}
