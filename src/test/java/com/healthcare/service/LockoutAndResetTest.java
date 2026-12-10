package com.healthcare.service;

import com.healthcare.DbTestBase;
import com.healthcare.exception.AccessDeniedException;
import com.healthcare.exception.AuthenticationException;
import com.healthcare.model.User;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class LockoutAndResetTest extends DbTestBase {
    private final AuthService auth = new AuthService(FAST_HASHER);
    private final ResetService resets = new ResetService(FAST_HASHER);

    //the demo accounts can log in
    @Test
    void demoAccountsCanLogIn() throws Exception {
        User user = auth.login("rahul@gmail.com", "password123", "Patient");
        assertEquals(5, user.getUserId());
        assertEquals("Patient", user.getRole());
        assertFalse(user.isMustChangePassword());
        assertEquals("Admin", auth.login("admin@healthcare.com", "admin123", "Admin").getRole());
    }

    //every login failure shows the same message
    @Test
    void everyFailureShowsTheSameMessage() {
        AuthenticationException unknown = assertThrows(AuthenticationException.class,
                () -> auth.login("nobody@nowhere.com", "whatever1", "Patient"));
        AuthenticationException wrongPassword = assertThrows(AuthenticationException.class,
                () -> auth.login("priya@gmail.com", "wrong-password1", "Patient"));
        AuthenticationException wrongRole = assertThrows(AuthenticationException.class,
                () -> auth.login("priya@gmail.com", "password123", "Admin"));
        assertEquals(unknown.getMessage(), wrongPassword.getMessage());
        assertEquals(unknown.getMessage(), wrongRole.getMessage());
    }

    //five failures lock the account even for the right password
    @Test
    void accountLocksAfterFiveFailuresEvenForTheRightPassword() throws Exception {
        for (int i = 0; i < 5; i++) {
            assertThrows(AuthenticationException.class,
                    () -> auth.login("aman@gmail.com", "bad-password" + 1, "Patient"));
        }
        assertNotNull(queryString("SELECT locked_until FROM users WHERE user_id = 7"));

        assertThrows(AuthenticationException.class, () -> auth.login("aman@gmail.com", "password123", "Patient"));
        assertTrue(auditCount("LOGIN_FAILURE", 7) >= 6);

        exec("UPDATE users SET locked_until = NULL, failed_attempts = 0 WHERE user_id = 7");
        assertEquals(7, auth.login("aman@gmail.com", "password123", "Patient").getUserId());
    }

    //the lock ends after its time
    @Test
    void lockExpiresAfterItsTime() throws Exception {
        exec("UPDATE users SET locked_until = NOW() - INTERVAL 1 MINUTE WHERE user_id = 3");
        assertEquals(3, auth.login("sneha.sharma@healthcare.com", "password123", "Doctor").getUserId());
        assertNull(queryString("SELECT locked_until FROM users WHERE user_id = 3"));
    }

    //a successful login resets the failure counter
    @Test
    void successfulLoginResetsTheFailureCounter() throws Exception {
        for (int i = 0; i < 4; i++) {
            assertThrows(AuthenticationException.class, () -> auth.login("priya@gmail.com", "nope-nope1", "Patient"));
        }
        assertEquals(4, queryInt("SELECT failed_attempts FROM users WHERE user_id = 6"));
        auth.login("priya@gmail.com", "password123", "Patient");
        assertEquals(0, queryInt("SELECT failed_attempts FROM users WHERE user_id = 6"));
    }

    //an old hash is upgraded at login
    @Test
    void oldHashIsUpgradedAtLogin() throws Exception {
        String weak = new com.healthcare.security.Pbkdf2PasswordHasher(10).hash("password123");
        exec("UPDATE users SET password_hash = '" + weak + "' WHERE user_id = 4");
        auth.login("rohan.mehta@healthcare.com", "password123", "Doctor");
        assertTrue(queryString("SELECT password_hash FROM users WHERE user_id = 4").startsWith("pbkdf2$1000$"));
    }

    private static final String RESET_EMAIL = "rohan.mehta@healthcare.com";

    //a valid code resets the password only once
    @Test
    void validCodeResetsThePasswordOnceOnly() throws Exception {
        String code = resets.issueCode(ADMIN, 4);
        assertEquals(6, code.length());
        resets.resetPassword(RESET_EMAIL, code, "newPassword1");
        assertEquals(4, auth.login(RESET_EMAIL, "newPassword1", "Doctor").getUserId());

        assertThrows(AuthenticationException.class, () -> resets.resetPassword(RESET_EMAIL, code, "another1Password"));
        exec("UPDATE users SET password_hash = '" + FAST_HASHER.hash("password123") + "' WHERE user_id = 4");
    }

    //only the hash of the code is stored
    @Test
    void onlyTheHashOfTheCodeIsStored() throws Exception {
        String code = resets.issueCode(ADMIN, 4);
        String stored = queryString("SELECT code_hash FROM password_reset_tokens WHERE user_id = 4 "
                + "AND used = FALSE ORDER BY token_id DESC LIMIT 1");
        assertEquals(64, stored.length());
        assertNotEquals(code, stored);
    }

    //an expired code is rejected
    @Test
    void expiredCodeIsRejected() throws Exception {
        String code = resets.issueCode(ADMIN, 4);
        exec("UPDATE password_reset_tokens SET expires_at = NOW() - INTERVAL 1 MINUTE "
                + "WHERE user_id = 4 AND used = FALSE");
        assertThrows(AuthenticationException.class, () -> resets.resetPassword(RESET_EMAIL, code, "newPassword2"));
    }

    //the sixth attempt is rejected even with the right code
    @Test
    void sixthAttemptIsRejectedEvenWithTheRightCode() throws Exception {
        String code = resets.issueCode(ADMIN, 4);
        String wrong = code.equals("000000") ? "111111" : "000000";
        for (int i = 0; i < 5; i++) {
            assertThrows(AuthenticationException.class, () -> resets.resetPassword(RESET_EMAIL, wrong, "newPassword3"));
        }
        assertThrows(AuthenticationException.class, () -> resets.resetPassword(RESET_EMAIL, code, "newPassword3"));
    }

    //a new code invalidates the older one
    @Test
    void newCodeInvalidatesTheOlderOne() throws Exception {
        String first = resets.issueCode(ADMIN, 4);
        String second = resets.issueCode(ADMIN, 4);
        if (!first.equals(second)) {
            assertThrows(AuthenticationException.class, () -> resets.resetPassword(RESET_EMAIL, first, "newPassword4"));
        }
        assertEquals(1, queryInt("SELECT COUNT(*) FROM password_reset_tokens WHERE user_id = 4 AND used = FALSE"));
    }

    //only admins can issue codes
    @Test
    void onlyAdminsMayIssueCodes() {
        assertThrows(AccessDeniedException.class, () -> resets.issueCode(PATIENT_5, 6));
        assertThrows(AccessDeniedException.class, () -> resets.issueCode(DOCTOR_2, 6));
    }

    //a weak new password is rejected before the code is checked
    @Test
    void weakNewPasswordIsRejectedBeforeTheCodeIsChecked() throws Exception {
        String code = resets.issueCode(ADMIN, 4);
        assertThrows(AuthenticationException.class, () -> resets.resetPassword(RESET_EMAIL, code, "short1"));

        resets.resetPassword(RESET_EMAIL, code, "goodPassword5");
        exec("UPDATE users SET password_hash = '" + FAST_HASHER.hash("password123") + "' WHERE user_id = 4");
    }

    //an admin-created user must change the temporary password
    @Test
    void adminCreatedUserMustChangeTheTemporaryPassword() throws Exception {
        AdminService admin = new AdminService(FAST_HASHER);
        AdminService.CreatedUser created = admin.addUser(ADMIN, "New Patient", "new.patient@test.com", "Patient", null);
        assertNotNull(created.temporaryPassword);
        assertTrue(created.temporaryPassword.length() >= 12);

        User user = auth.login("new.patient@test.com", created.temporaryPassword, "Patient");
        assertTrue(user.isMustChangePassword());

        auth.completeForcedChange(user, "myOwnPassword7");
        assertFalse(auth.login("new.patient@test.com", "myOwnPassword7", "Patient").isMustChangePassword());
        assertThrows(AuthenticationException.class,
                () -> auth.login("new.patient@test.com", created.temporaryPassword, "Patient"));
    }
}
