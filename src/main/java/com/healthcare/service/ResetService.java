package com.healthcare.service;

import com.healthcare.dao.AuditDAO;
import com.healthcare.dao.ResetTokenDAO;
import com.healthcare.dao.UserDAO;
import com.healthcare.exception.AccessDeniedException;
import com.healthcare.exception.AuthenticationException;
import com.healthcare.exception.DataAccessException;
import com.healthcare.model.Permission;
import com.healthcare.model.User;
import com.healthcare.security.PasswordHasher;
import com.healthcare.security.Pbkdf2PasswordHasher;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.LocalDateTime;
import java.util.HexFormat;
import java.util.Optional;

public class ResetService {
    public static final int CODE_MINUTES = 10;
    public static final int MAX_ATTEMPTS = 5;
    public static final String INVALID = "The code is invalid or has expired.";

    private static final SecureRandom RANDOM = new SecureRandom();

    private final UserDAO users = new UserDAO();
    private final ResetTokenDAO tokens = new ResetTokenDAO();
    private final AuditDAO audit = new AuditDAO();
    private final PasswordHasher hasher;

    public ResetService() {
        this(new Pbkdf2PasswordHasher());
    }

    public ResetService(PasswordHasher hasher) {
        this.hasher = hasher;
    }

    //creates a reset code for a user (admin only)
    public String issueCode(User admin, int targetUserId) throws AccessDeniedException, DataAccessException {
        if (admin == null || !admin.can(Permission.ISSUE_RESET_CODES)) {
            audit.logQuietly(admin, AuditDAO.ACCESS_DENIED, "reset_code", String.valueOf(targetUserId),
                    "issue reset code without permission", false);
            throw new AccessDeniedException("Only administrators can issue reset codes.");
        }
        String code = String.format("%06d", RANDOM.nextInt(1_000_000));
        tokens.replaceToken(targetUserId, hash(targetUserId, code), LocalDateTime.now().plusMinutes(CODE_MINUTES));
        audit.log(admin, AuditDAO.RESET_CODE_ISSUED, "user", String.valueOf(targetUserId), null, true);
        return code;
    }

    //checks the code and sets the new password
    public void resetPassword(String email, String code, String newPassword)
            throws AuthenticationException, DataAccessException {
        String problem = AuthService.checkPasswordRules(newPassword);
        if (problem != null) {
            throw new AuthenticationException(problem);
        }

        Optional<UserDAO.LoginRow> user = users.findActiveByEmail(email);
        if (user.isEmpty()) {
            throw new AuthenticationException(INVALID);
        }
        int userId = user.get().userId;

        ResetTokenDAO.Token token = tokens.findActive(userId).orElse(null);
        if (token == null || token.attempts >= MAX_ATTEMPTS) {
            throw fail(userId, email, "no usable code");
        }
        if (token.expiresAt.isBefore(LocalDateTime.now())) {
            tokens.invalidate(token.tokenId);
            throw fail(userId, email, "expired code");
        }

        boolean match = MessageDigest.isEqual(
                hash(userId, code == null ? "" : code.trim()).getBytes(StandardCharsets.UTF_8),
                token.codeHash.getBytes(StandardCharsets.UTF_8));
        if (!match) {
            tokens.recordWrongAttempt(token.tokenId, MAX_ATTEMPTS);
            throw fail(userId, email, "wrong code");
        }

        if (!tokens.consumeAndSetPassword(token.tokenId, userId, hasher.hash(newPassword))) {
            throw fail(userId, email, "code already used");
        }
        audit.log(userId, email, AuditDAO.PASSWORD_RESET, "user", String.valueOf(userId), null, true);
    }

    //logs a failed reset and returns the generic error
    private AuthenticationException fail(int userId, String email, String why) throws DataAccessException {
        audit.log(userId, email, AuditDAO.PASSWORD_RESET, "user", String.valueOf(userId), why, false);
        return new AuthenticationException(INVALID);
    }

    //hashes a reset code together with the user id
    static String hash(int userId, String code) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(md.digest((userId + ":" + code).getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
