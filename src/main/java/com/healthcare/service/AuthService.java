package com.healthcare.service;

import com.healthcare.dao.AuditDAO;
import com.healthcare.dao.UserDAO;
import com.healthcare.exception.AuthenticationException;
import com.healthcare.exception.DataAccessException;
import com.healthcare.model.User;
import com.healthcare.model.UserFactory;
import com.healthcare.security.PasswordHasher;
import com.healthcare.security.Pbkdf2PasswordHasher;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Optional;

public class AuthService {
    public static final String GENERIC_FAILURE = "Invalid email, password or role.";
    public static final int MAX_ATTEMPTS = 5;
    public static final int LOCK_MINUTES = 15;
    public static final int MIN_PASSWORD_LENGTH = 8;

    private final UserDAO users = new UserDAO();
    private final AuditDAO audit = new AuditDAO();
    private final PasswordHasher hasher;

    private volatile String dummyHash;

    public AuthService() {
        this(new Pbkdf2PasswordHasher());
    }

    public AuthService(PasswordHasher hasher) {
        this.hasher = hasher;
    }

    //returns the hash used to keep timing equal for unknown emails
    private String dummyHash() {
        String local = dummyHash;
        if (local == null) {
            local = hasher.hash("not-a-real-password");
            dummyHash = local;
        }
        return local;
    }

    //returns the password hasher in use
    public PasswordHasher hasher() {
        return hasher;
    }

    //returns an error text if the password is too weak, otherwise null
    public static String checkPasswordRules(String password) {
        if (password == null || password.length() < MIN_PASSWORD_LENGTH) {
            return "The password must have at least " + MIN_PASSWORD_LENGTH + " characters.";
        }
        boolean letter = password.chars().anyMatch(Character::isLetter);
        boolean digit = password.chars().anyMatch(Character::isDigit);
        if (!letter || !digit) {
            return "The password must contain at least one letter and one digit.";
        }
        return null;
    }

    //checks the login and returns the user
    public User login(String email, String password, String role)
            throws AuthenticationException, DataAccessException {
        Optional<UserDAO.LoginRow> found = users.findForLogin(email, role);

        if (found.isEmpty()) {
            hasher.verify(password, dummyHash());
            audit.log(null, email, AuditDAO.LOGIN_FAILURE, "user", null, "unknown e-mail / role / inactive", false);
            throw new AuthenticationException(GENERIC_FAILURE);
        }

        UserDAO.LoginRow row = found.get();

        if (row.lockedUntil != null && row.lockedUntil.isAfter(LocalDateTime.now())) {
            audit.log(row.userId, row.email, AuditDAO.LOGIN_FAILURE, "user", String.valueOf(row.userId),
                    "account locked", false);
            throw new AuthenticationException(GENERIC_FAILURE);
        }

        if (!hasher.verify(password, row.passwordHash)) {
            boolean locked = users.recordFailure(row.userId, MAX_ATTEMPTS,
                    LocalDateTime.now().plusMinutes(LOCK_MINUTES));
            audit.log(row.userId, row.email, AuditDAO.LOGIN_FAILURE, "user", String.valueOf(row.userId),
                    locked ? "wrong password - account locked" : "wrong password", false);
            throw new AuthenticationException(GENERIC_FAILURE);
        }

        String upgraded = hasher.needsRehash(row.passwordHash) ? hasher.hash(password) : null;
        users.recordSuccess(row.userId, upgraded);
        audit.log(row.userId, row.email, AuditDAO.LOGIN_SUCCESS, "user", String.valueOf(row.userId), null, true);

        User user = UserFactory.fromRow(row.userId, row.fullName, row.email, row.role);
        user.setMustChangePassword(row.mustChangePassword);
        return user;
    }

    //registers a new patient
    public boolean registerPatient(String fullName, String email, String phone, String password,
                                   LocalDate dob, String gender, String bloodGroup, String address,
                                   String emergencyPhone) throws AuthenticationException, DataAccessException {
        String problem = checkPasswordRules(password);
        if (problem != null) {
            throw new AuthenticationException(problem);
        }
        return users.registerPatient(fullName, email, phone, hasher.hash(password),
                dob, gender, bloodGroup, address, emergencyPhone);
    }

    //changes the password after checking the current one
    public void changePassword(User actor, String currentPassword, String newPassword)
            throws AuthenticationException, DataAccessException {
        String problem = checkPasswordRules(newPassword);
        if (problem != null) {
            throw new AuthenticationException(problem);
        }
        UserDAO.LoginRow row = users.findById(actor.getUserId())
                .orElseThrow(() -> new AuthenticationException(GENERIC_FAILURE));

        if (!hasher.verify(currentPassword, row.passwordHash)) {
            audit.log(actor, AuditDAO.PASSWORD_CHANGE, "user", String.valueOf(actor.getUserId()),
                    "wrong current password", false);
            throw new AuthenticationException("The current password is wrong.");
        }
        users.updatePassword(actor.getUserId(), hasher.hash(newPassword), false);
        audit.log(actor, AuditDAO.PASSWORD_CHANGE, "user", String.valueOf(actor.getUserId()), null, true);
    }

    //sets the new password after a first login with a temporary one
    public void completeForcedChange(User actor, String newPassword)
            throws AuthenticationException, DataAccessException {
        if (!actor.isMustChangePassword()) {
            throw new AuthenticationException("A password change is not required for this account.");
        }
        String problem = checkPasswordRules(newPassword);
        if (problem != null) {
            throw new AuthenticationException(problem);
        }
        users.updatePassword(actor.getUserId(), hasher.hash(newPassword), false);
        actor.setMustChangePassword(false);
        audit.log(actor, AuditDAO.PASSWORD_CHANGE, "user", String.valueOf(actor.getUserId()),
                "temporary password replaced", true);
    }
}
